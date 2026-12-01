# Administration API

All `/api/admin/**` routes require `Authorization: Bearer <access-token>` and the
current database role `ADMIN`. Anonymous callers and ordinary users receive HTTP
403 with `{"errorCode":"ADMIN_REQUIRED","message":"..."}`. JWT role claims are not
trusted for authorization; every authenticated request reloads the active account.
No administrator or password is seeded by the application.

`POST /api/users/login` and `GET /api/users/me` return
`{id,userId,nickname,role}`, where `role` is `USER` or `ADMIN`. The login response
continues to expose the access token in the `Authorization` response header.

## Lists and actions

All paginated routes accept zero-based `page` (default `0`) and `size` (default
`20`, range `1..100`) and return:

```json
{
  "items": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

Lists sort newest IDs first. `q` is a case-insensitive, literal substring search;
`%` and `_` are not wildcard operators. Invalid pagination/version/IP input returns
400. Timestamps are ISO-8601 local date-times, matching existing database auditing.
Historic accounts have null IP/login timestamps until their next login.

| Method | Route | Request / response |
| --- | --- | --- |
| GET | `/api/admin/users?q=&page=0&size=20` | Page of users, excluding soft-deleted accounts; searches user ID, nickname, signup IP and last-login IP |
| PUT | `/api/admin/users/{id}/ban` | Optional JSON `{"reason":"..."}`; returns updated user |
| DELETE | `/api/admin/users/{id}/ban` | Returns updated, unbanned user |
| GET | `/api/admin/ip-bans?page=0&size=20` | Page of IP bans |
| POST | `/api/admin/ip-bans` | JSON `{"ip":"203.0.113.10","reason":"..."}`; 201 with created IP ban |
| DELETE | `/api/admin/ip-bans/{id}` | 204 |
| GET | `/api/admin/maps?version=v2&q=&page=0&size=20` | Page of all authors' maps, including private maps; searches name/author |
| DELETE | `/api/admin/maps/{id}?version=v2` | 204, deletes any author's map and its mapped child rows |
| GET | `/api/admin/rooms` | Array of existing `V2RoomSummary` objects |
| DELETE | `/api/admin/rooms/{roomName}` | 204; URL-encode the room name |

User and IP-ban path IDs are numeric database IDs, not usernames or IP strings.
Reasons are optional and limited to 255 characters. Administrator accounts,
including the calling admin, cannot be banned or unbanned through these endpoints
(403 `ADMIN_PROTECTED`).

User item:

```text
{id,userId,nickname,role,banned,bannedAt,banReason,signupIp,lastLoginIp,lastLoginAt,createdAt}
```

IP-ban item:

```text
{id,ip,reason,createdBy,createdAt}
```

Map item:

```text
{id,version,name,createdBy,visibility,createdAt}
```

`version` is `v2` (default) or `legacy`; IDs belong to separate stores and may
overlap. V2 `createdBy` is a **nickname**, while legacy `createdBy` is a login user
ID. Legacy boolean visibility is returned as `public`/`private`. Deleting a map
does not delete shared uploaded assets or interrupt rooms already using a runtime
copy of that map.

Room item (same as the lobby):

```text
{name,hostNickname,participantCount,maxParticipants,phase,map}
```

Force-close removes the room and all session memberships, then broadcasts on
`/topic/v2/rooms/{roomName}`:

```json
{
  "type": "room.closed",
  "roomName": "example",
  "payload": {
    "snapshot": null,
    "message": "Room closed by an administrator.",
    "actorNickname": null,
    "accepted": true,
    "chatMessage": null
  },
  "serverTimestamp": "2026-01-01T00:00:00Z"
}
```

Clients must leave the room/return to the lobby on `room.closed`. The shared socket
itself stays available; stale disconnects cannot modify a newly created room.

## Account and IP enforcement

Errors use `{errorCode,message}`. Banned account login and authenticated REST
requests return 403 `USER_BANNED`. Ban also deletes the stored refresh token.
Unbanning restores access; already-issued, unexpired access tokens become usable
again. Missing/deleted accounts, invalid tokens, and refresh tokens used as access
tokens return 401 `UNAUTHORIZED`.

IP bans apply before REST/login and both WebSocket handshakes (`/ws` SockJS and
`/ws/game`). Rejections return 403 `IP_BANNED`. IPs are exact IPv4/IPv6 literals,
canonicalized before storage/comparison; hostnames, CIDR ranges and zone IDs are
not accepted. Duplicate bans return 409 `IP_ALREADY_BANNED`; a missing ban returns
404 `IP_BAN_NOT_FOUND`.

Client IP resolution is `CF-Connecting-IP`, then the first `X-Forwarded-For`
entry, then `remoteAddr`. **Deploy only behind the trusted Cloudflare Tunnel proxy,
with direct backend access blocked**, because these headers are deliberately
trusted. IPs are recorded on signup and successful JSON/form login. Banning your
own IP also blocks your admin requests; recovery then requires operator access.

Authenticated WebSocket clients must send a STOMP CONNECT native header:

```text
Authorization: Bearer <access-token>
```

CONNECT validates token category, expiry, live account and role. Account/IP status
is rechecked on subsequent inbound STOMP commands, so an already connected banned
client cannot send/subscribe. STOMP errors include `USER_BANNED`, `IP_BANNED`, or
`UNAUTHORIZED`. Anonymous guest play remains available; an account ban alone does
not prohibit someone returning as a guest. An IP ban blocks guest connections too.

Normal v2 map create/update/delete operations still require the authenticated
owner; admins delete arbitrary maps via `/api/admin/maps`. The `viewer` query
parameter cannot impersonate an owner. Anonymous map list/detail/song reads only
expose public maps. A private map cannot be selected for a room using a forged
`hostNickname`.

## Schema and operations

Hibernate `ddl-auto: update` adds the following nullable fields to `users`:

| Column | MySQL type | Meaning |
| --- | --- | --- |
| `banned_at` | `datetime(6)` | Non-null means banned |
| `ban_reason` | `varchar(255)` | Optional moderation reason |
| `signup_ip` | `varchar(45)` | Canonical signup address |
| `last_login_ip` | `varchar(45)` | Canonical last successful login address |
| `last_login_at` | `datetime(6)` | Last successful login time |

New table `ip_bans`: `id bigint` identity primary key; `ip varchar(45)` not null
unique; `reason varchar(255)` nullable; `created_by varchar(20)` not null;
`created_at`/`updated_at datetime(6)` not null. `created_by` is a plain user ID,
not a foreign key. The Java `users.role` enum now includes `ADMIN`; fresh MySQL
schemas use a native enum containing `ADMIN` and `USER`.

**Existing native `ENUM('USER')` columns require an explicit migration.** Hibernate
`ddl-auto: update` does not reliably expand enum values (reproduced with a retained
user in an old H2/MySQL-mode schema). After a backup and before first promotion,
run [`scripts/migrate-admin-role.sql`](../scripts/migrate-admin-role.sql):

```sql
ALTER TABLE users MODIFY COLUMN role ENUM('USER','ADMIN') NOT NULL;
```

Verify `SHOW COLUMNS FROM users LIKE 'role'` includes `ADMIN` before promotion.
MySQL DDL commits implicitly: this schema step is separate from the account-reset
transaction. The application does not write `ADMIN` during startup or ordinary
registration, so existing USER-only databases can run until the operator performs
this migration and promotion. `mysqlTest` includes a pre-existing USER-only enum
schema regression with retained accounts and nullable-column checks.

When resetting accounts while preserving maps, transfer **both**
`maps.user_id` (login ID) and `v2_maps.created_by` (nickname) to the retained
administrator. Clear Redis `refresh:<userId>` keys and restart the backend to
clear in-process refresh-token fallbacks. Deployment/account resets are separate
operator actions, never automatic application startup behavior.

Run locally with `.\gradlew.bat bootRun` (port 8080, file-backed H2).
For a local admin fixture, register an ordinary disposable account and update its
`users.role` to `ADMIN` in the **isolated local** database. Do not commit credentials.

Validation:

```powershell
.\gradlew.bat test
.\gradlew.bat mysqlTest # Docker required; separate MySQL-tagged tests
```
