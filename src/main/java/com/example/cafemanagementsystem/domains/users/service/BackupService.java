package com.example.cafemanagementsystem.domains.system.service;

import com.example.cafemanagementsystem.domains.menu.entity.Menu;
import com.example.cafemanagementsystem.domains.menu.repository.MenuRepository;
import com.example.cafemanagementsystem.domains.order.entity.CafeOrder;
import com.example.cafemanagementsystem.domains.order.repository.CafeOrderRepository;
import com.example.cafemanagementsystem.global.exception.BusinessException;
import com.example.cafemanagementsystem.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * SYS-04 데이터 백업.
 * 메뉴와 주문 내용을 CSV 파일로 저장합니다. 매일 새벽 3시에 자동 실행되고, 직원 화면에서 수동으로도 실행할 수 있습니다.
 * (DB 전체 백업이 필요하면 MySQL의 mysqldump를 따로 쓰세요.)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BackupService {

    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final MenuRepository menuRepository;
    private final CafeOrderRepository orderRepository;

    @Value("${cafe.backup-dir}")
    private String backupDir;

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional(readOnly = true)   // 자동 실행에서도 지연 로딩(category)이 동작하도록
    public void scheduledBackup() {
        try {
            Path file = backup();
            log.info("자동 백업 완료: {}", file);
        } catch (BusinessException e) {
            log.error("자동 백업 실패", e);
        }
    }

    @Transactional(readOnly = true)
    public Path backup() {
        try {
            Path dir = Paths.get(backupDir);
            Files.createDirectories(dir);
            Path file = dir.resolve("backup-" + LocalDateTime.now().format(FILE_TIME) + ".csv");
            Files.writeString(file, buildCsv(), StandardCharsets.UTF_8);
            return file;
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.BACKUP_FAILED);
        }
    }

    private String buildCsv() {
        StringBuilder sb = new StringBuilder();

        sb.append("[MENU]\n");
        sb.append("id,category,name,price,status,deleted\n");
        for (Menu m : menuRepository.findAll()) {
            sb.append(m.getId()).append(',')
                    .append(csv(m.getCategory().getName())).append(',')
                    .append(csv(m.getName())).append(',')
                    .append(m.getPrice()).append(',')
                    .append(m.getStatus()).append(',')
                    .append(m.isDeleted()).append('\n');
        }

        sb.append("\n[ORDER]\n");
        sb.append("id,orderNo,type,status,totalAmount,createdAt\n");
        for (CafeOrder o : orderRepository.findAll()) {
            sb.append(o.getId()).append(',')
                    .append(csv(o.getOrderNo())).append(',')
                    .append(o.getOrderType()).append(',')
                    .append(o.getStatus()).append(',')
                    .append(o.getTotalAmount()).append(',')
                    .append(o.getCreatedAt()).append('\n');
        }
        return sb.toString();
    }

    /** CSV 값에 쉼표나 따옴표가 있어도 깨지지 않도록 감쌉니다. */
    private String csv(String value) {
        if (value == null) {
            return "";
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}