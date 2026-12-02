package com.game.werewolf.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Endpoint để Frontend kết nối lần đầu tiên (Handshake)
        // setAllowedOriginPatterns("*") cho phép mọi domain kết nối (tránh lỗi CORS khi test)
        registry.addEndpoint("/ws-werewolf")
                .setAllowedOriginPatterns("*")
                .withSockJS(); // Hỗ trợ fallback nếu trình duyệt cũ không có WebSocket
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // 1. Các tiền tố kênh mà Server sẽ bắn dữ liệu về cho Client (Frontend lắng nghe)
        // - "/topic": Dùng cho chat tổng, thông báo chung cho cả phòng (VD: /topic/room/1234)
        // - "/queue": Dùng cho tin nhắn riêng tư (VD: báo kết quả soi cho riêng Tiên tri, hoặc chat riêng của Sói)
        registry.enableSimpleBroker("/topic", "/queue");

        // 2. Tiền tố để Client gửi dữ liệu lên Server (VD: Client gửi hành động lên /app/game.action)
        registry.setApplicationDestinationPrefixes("/app");
        
        // Tiền tố dành riêng cho tin nhắn cá nhân hóa theo từng user
        registry.setUserDestinationPrefix("/user");
    }
}