package com.hmdp.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class KafkaConfig {

    // 创建默认主题
    @Bean
    public NewTopic orderTopic() {
        return new NewTopic("order-topic", 3, (short) 1);
    }

    @Bean
    public NewTopic shopTopic() {
        return new NewTopic("shop-topic", 3, (short) 1);
    }

    @Bean
    public NewTopic userTopic() {
        return new NewTopic("user-topic", 3, (short) 1);
    }
}
