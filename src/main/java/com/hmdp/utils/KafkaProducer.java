package com.hmdp.utils;

import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Slf4j
@Component
public class KafkaProducer {

    @Resource
    private KafkaTemplate<String, String> kafkaTemplate;

    /**
     * 发送消息到Kafka
     * @param topic 主题
     * @param key 键
     * @param message 消息内容
     */
    public void sendMessage(String topic, String key, Object message) {
        try {
            String jsonMessage = JSONUtil.toJsonStr(message);
            kafkaTemplate.send(topic, key, jsonMessage);
            log.info("发送消息到Kafka成功，topic: {}, key: {}", topic, key);
        } catch (Exception e) {
            log.error("发送消息到Kafka失败，topic: {}, key: {}", topic, key, e);
        }
    }

    /**
     * 发送消息到Kafka（默认key）
     * @param topic 主题
     * @param message 消息内容
     */
    public void sendMessage(String topic, Object message) {
        sendMessage(topic, null, message);
    }
}
