package com.distributedapp.services;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.DeliverCallback;

public class RabbitMQService implements AutoCloseable {
    private final String hostName;
    private final int port;
    private final String userName;
    private final String password;
    private final String queueName;
    
    private Connection connection;
    private Channel channel;
    
    public RabbitMQService(String hostName, int port, String userName, String password, String queueName) {
        this.hostName = hostName;
        this.port = port;
        this.userName = userName;
        this.password = password;
        this.queueName = queueName;
    }
    
    public void connect() throws IOException, TimeoutException {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(hostName);
        factory.setPort(port);
        factory.setUsername(userName);
        factory.setPassword(password);
        factory.setVirtualHost("/");
        factory.setConnectionTimeout(10000);
        factory.setRequestedHeartbeat(60);
        factory.setAutomaticRecoveryEnabled(true);
        factory.setNetworkRecoveryInterval(10000);
        
        connection = factory.newConnection();
        channel = connection.createChannel();
        channel.queueDeclare(queueName, false, false, false, null);
    }
    
    public void sendMessage(String message) throws IOException {
        if (channel == null) {
            throw new IllegalStateException("Channel is not initialized. Call connect() first.");
        }
        channel.basicPublish("", queueName, null, message.getBytes(StandardCharsets.UTF_8));
    }
    
    public void startConsuming(Consumer<String> messageHandler) throws IOException {
        if (channel == null) {
            throw new IllegalStateException("Channel is not initialized. Call connect() first.");
        }
        
        DeliverCallback deliverCallback = (consumerTag, delivery) -> {
            String message = new String(delivery.getBody(), StandardCharsets.UTF_8);
            try {
                messageHandler.accept(message);
            } catch (Exception e) {
                System.err.println("-- Error processing message: " + e.getMessage());
            }
        };
        
        channel.basicConsume(queueName, true, deliverCallback, consumerTag -> {});
    }
    
    @Override
    public void close() {
        try {
            if (channel != null && channel.isOpen()) {
                channel.close();
            }
            if (connection != null && connection.isOpen()) {
                connection.close();
            }
        } catch (IOException | TimeoutException e) {
            System.err.println("-- Error closing RabbitMQ connection: " + e.getMessage());
        }
    }
}
