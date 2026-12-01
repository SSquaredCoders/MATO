package com.lshzzz.mato.model.admin;

import com.lshzzz.mato.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "ip_bans")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IpBan extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 45)
    private String ip;

    @Column(length = 255)
    private String reason;

    @Column(nullable = false, length = 20)
    private String createdBy;

    public IpBan(String ip, String reason, String createdBy) {
        this.ip = ip;
        this.reason = reason;
        this.createdBy = createdBy;
    }
}
