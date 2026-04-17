package com.hmdp.utils;

import cn.hutool.json.JSONUtil;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.service.IVoucherOrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Slf4j
@Component
public class KafkaConsumer {

    @Resource
    private IVoucherOrderService voucherOrderService;

    /**
     * 监听订单主题
     * @param message 消息内容
     */
    @KafkaListener(topics = "order-topic", groupId = "hm-dianping-group")
    public void listenOrderTopic(String message) {
        try {
            log.info("接收到订单消息: {}", message);
            // 解析订单消息
            VoucherOrder voucherOrder = JSONUtil.toBean(message, VoucherOrder.class);
            // 调用订单服务创建订单
            voucherOrderService.createVoucherOrder(voucherOrder);
        } catch (Exception e) {
            log.error("处理订单消息失败", e);
        }
    }

    /**
     * 监听店铺主题
     * @param message 消息内容
     */
    @KafkaListener(topics = "shop-topic", groupId = "hm-dianping-group")
    public void listenShopTopic(String message) {
        try {
            log.info("接收到店铺消息: {}", message);
            // 处理店铺消息的逻辑
            // 例如：更新店铺信息、缓存等
        } catch (Exception e) {
            log.error("处理店铺消息失败", e);
        }
    }

    /**
     * 监听用户主题
     * @param message 消息内容
     */
    @KafkaListener(topics = "user-topic", groupId = "hm-dianping-group")
    public void listenUserTopic(String message) {
        try {
            log.info("接收到用户消息: {}", message);
            // 处理用户消息的逻辑
            // 例如：更新用户信息、发送通知等
        } catch (Exception e) {
            log.error("处理用户消息失败", e);
        }
    }
}
