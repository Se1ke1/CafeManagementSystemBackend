package com.example.cafemanagementsystem.global.sse;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 실시간 동기화(SYS-03, CUS-20)를 위한 SSE 발송기.
 * 주제(topic)별로 연결된 클라이언트에게 변경 알림을 보냅니다.
 * 예: "orders"(직원 주문 목록), "menus"(메뉴 변경), "order:주문번호"(고객 주문 상태)
 */
@Component
public class SseBroker {

    private static final long TIMEOUT_MILLIS = 30L * 60 * 1000;
    private final Map<String, List<SseEmitter>> subscribers = new ConcurrentHashMap<>();

    public SseEmitter subscribe(String topic) {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MILLIS);
        subscribers.computeIfAbsent(topic, k -> new CopyOnWriteArrayList<>()).add(emitter);

        emitter.onCompletion(() -> remove(topic, emitter));
        emitter.onTimeout(() -> remove(topic, emitter));
        emitter.onError(e -> remove(topic, emitter));

        try {
            emitter.send(SseEmitter.event().name("connected").data("ok"));
        } catch (IOException | IllegalStateException e) {
            remove(topic, emitter);
        }
        return emitter;
    }

    /** 지금 바로 알림을 보냅니다. 트랜잭션 밖에서 쓰는 용도입니다. */
    public void publish(String topic, String data) {
        List<SseEmitter> list = subscribers.get(topic);
        if (list == null) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name("update").data(data));
            } catch (IOException | IllegalStateException e) {
                remove(topic, emitter);
            }
        }
    }

    /**
     * 트랜잭션이 커밋된 뒤에 알림을 보냅니다.
     * 알림을 받은 화면이 바로 다시 조회해도 변경된 값이 보이도록 하기 위해서입니다.
     */
    public void publishAfterCommit(String topic, String data) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish(topic, data);
                }
            });
        } else {
            publish(topic, data);
        }
    }

    private void remove(String topic, SseEmitter emitter) {
        List<SseEmitter> list = subscribers.get(topic);
        if (list != null) {
            list.remove(emitter);
        }
    }
}