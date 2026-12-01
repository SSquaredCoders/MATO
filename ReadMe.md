## Administrator API

See [Administration API](docs/admin-api.md) for role-based access, user/IP bans,
map moderation, room force-close events, and schema/deployment notes.

### **✅ 프로젝트 README 작성**
현재 **Spring Boot + React 기반의 "노래 맞추기" 웹앱**을 개발 중이니까,  
기본적인 **설명 & 실행 방법**이 포함된 `README.md`를 작성해보자! 🚀

---

## **📌 기본 README 구조**
1️⃣ **프로젝트 소개**  
2️⃣ **기능 목록**  
3️⃣ **설치 및 실행 방법**  
4️⃣ **API 엔드포인트 정리**  
5️⃣ **기술 스택**

---

### **📝 초안: `README.md`**
📌 **기본적인 프로젝트 설명 포함**
```md
# 🎵 노래 맞추기 웹앱

## 📌 프로젝트 소개
**노래 맞추기 웹앱**은 여러 명이 함께 특정 음악을 듣고 정답을 맞히는 게임입니다.  
방을 만들고, 미리 제작된 맵을 실행하여 다양한 노래를 맞히는 방식으로 진행됩니다.  

---

## 🚀 주요 기능
✅ **방 만들기 & 참가하기**  
✅ **미리 만들어진 맵 실행 (유튜브/업로드된 오디오 파일 활용)**  
✅ **WebSocket 기반 실시간 채팅 & 정답 입력**  
✅ **노래 정답 체크 & 점수 계산**  
✅ **유튜브 오디오 다운로드 및 파일 업로드 기능**  

---

## ⚙️ 설치 및 실행 방법
### 1️⃣ 백엔드(Spring Boot) 실행
```bash
./gradlew bootRun  # 또는
mvn spring-boot:run
```

### 2️⃣ 프론트엔드(React) 실행
```bash
cd frontend
npm install
npm run dev
```

---

## 📡 API 엔드포인트 정리
### 🔹 **유튜브 메타데이터 조회**
맵 만들기에서 `POST /api/songs/bulk-meta`에 `{"urls":["https://www.youtube.com/watch?v=ToASX6axGuw"]}`를 보내면 입력 순서대로 `youtubeUrl`, `title`, `artist`, `success`를 반환합니다. 조회할 수 없는 영상은 해당 항목만 `success: false`입니다. 메타데이터는 `https://noembed.com/embed`에서 조회하며, YouTube API 키나 yt-dlp는 사용하지 않습니다.

### 🔹 **오디오 업로드 관련**
| HTTP Method | Endpoint         | 설명 |
|------------|-----------------|------|
| `POST`     | `/upload/youtube` | 유튜브 오디오 다운로드 |
| `POST`     | `/upload/file`   | 파일(mp3/mp4) 업로드 |
| `GET`      | `/audio/{filename}` | 업로드된 오디오 파일 스트리밍 |

### 🔹 **방 & 게임 관련**
| HTTP Method | Endpoint        | 설명 |
|------------|----------------|------|
| `POST`     | `/rooms/create` | 방 생성 |
| `GET`      | `/rooms`        | 방 목록 조회 |
| `POST`     | `/game/start`   | 게임 시작 |
| `POST`     | `/game/answer`  | 정답 제출 |

---

## 🛠️ 기술 스택
✅ **백엔드**: Spring Boot, Spring WebSocket, JPA  
✅ **프론트엔드**: React, Vite, Axios  
✅ **DB**: H2 (개발용), MySQL (추후)  
✅ **기타**: yt-dlp (유튜브 오디오 다운로드), SockJS & STOMP (웹소켓)

---

## 📌 개발 진행 상황
- [x] 방 만들기 & 참가 기능
- [x] 채팅 & WebSocket 연결
- [x] 유튜브 오디오 다운로드 API
- [ ] **재생 구간 설정 기능 추가** ⏳
- [ ] **맵 생성 & 관리 기능 추가** ⏳
- [ ] **점수 계산 및 게임 종료 기능 추가** ⏳

---

## 📩 문의 & 기여
- 이 프로젝트는 계속 업데이트될 예정입니다!
- 기능 제안 또는 버그 리포트는 **Issues** 탭을 활용해주세요.
- 기여를 원하시면 **Pull Request** 환영합니다! 🎉
```

