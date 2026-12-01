package com.lshzzz.mato.repository;

import com.lshzzz.mato.model.admin.IpBan;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IpBanRepository extends JpaRepository<IpBan, Long> {
    boolean existsByIp(String ip);
}
