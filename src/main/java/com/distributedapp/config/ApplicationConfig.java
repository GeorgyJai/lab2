package com.distributedapp.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class ApplicationConfig {
    private String serverIp;
    private boolean useSockets;
    private boolean useRabbitMQ;
    private int socketPort;
    
    private String postgresHost;
    private int postgresHostPort;
    private int postgresContainerPort;
    private String postgresDatabase;
    private String postgresUsername;
    private String postgresPassword;
    
    private String sqliteConnectionString;
    
    public ApplicationConfig() {
        loadProperties();
    }
    
    private void loadProperties() {
        Properties props = new Properties();
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            if (input == null) {
                System.out.println("-- Unable to find application.properties");
                return;
            }
            props.load(input);
            
            this.serverIp = props.getProperty("server.ip", "localhost");
            this.useSockets = Boolean.parseBoolean(props.getProperty("use.sockets", "false"));
            this.useRabbitMQ = Boolean.parseBoolean(props.getProperty("use.rabbitmq", "true"));
            this.socketPort = Integer.parseInt(props.getProperty("socket.port", "13000"));
            
            this.postgresHost = props.getProperty("postgres.host", "localhost");
            this.postgresHostPort = Integer.parseInt(props.getProperty("postgres.host.port", "5433"));
            this.postgresContainerPort = Integer.parseInt(props.getProperty("postgres.container.port", "5432"));
            this.postgresDatabase = props.getProperty("postgres.database", "company");
            this.postgresUsername = props.getProperty("postgres.username", "postgres");
            this.postgresPassword = props.getProperty("postgres.password", "postgres");
            
            this.sqliteConnectionString = props.getProperty("sqlite.connection.string", "jdbc:sqlite:company.db");
        } catch (IOException ex) {
            System.out.println("-- Error loading properties: " + ex.getMessage());
        }
    }
    
    public String getServerIp() {
        return serverIp;
    }
    
    public boolean isUseSockets() {
        return useSockets;
    }
    
    public boolean isUseRabbitMQ() {
        return useRabbitMQ;
    }
    
    public int getSocketPort() {
        return socketPort;
    }
    
    public String getPostgresHost() {
        return postgresHost;
    }
    
    public int getPostgresHostPort() {
        return postgresHostPort;
    }
    
    public int getPostgresContainerPort() {
        return postgresContainerPort;
    }
    
    public String getPostgresDatabase() {
        return postgresDatabase;
    }
    
    public String getPostgresUsername() {
        return postgresUsername;
    }
    
    public String getPostgresPassword() {
        return postgresPassword;
    }
    
    public String getSqliteConnectionString() {
        return sqliteConnectionString;
    }
    
    public String getPostgresConnectionString() {
        return String.format("jdbc:postgresql://%s:%d/%s?user=%s&password=%s",
            postgresHost, postgresHostPort, postgresDatabase, postgresUsername, postgresPassword);
    }
}
