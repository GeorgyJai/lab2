package com.distributedapp;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.distributedapp.config.ApplicationConfig;
import com.distributedapp.services.EncryptionService;
import com.distributedapp.services.PostgresService;
import com.distributedapp.services.RabbitMQService;
import com.distributedapp.services.SqliteService;
import com.google.gson.Gson;

public class Program {
    private static ApplicationConfig config;
    private static EncryptionService encryptionService;
    private static final Gson gson = new Gson();
    
    public static void main(String[] args) {
        System.out.println(" Starting DistributedApp...");
        
        // Check Docker
        if (!isDockerRunning()) {
            System.out.println("-- Docker is not running or not installed. Please start Docker and try again.");
            return;
        }
        
        config = new ApplicationConfig();
        
        try {
            encryptionService = new EncryptionService();
        } catch (Exception e) {
            System.out.println("-- Failed to initialize encryption service: " + e.getMessage());
            return;
        }
        
        if (args.length == 0) {
            System.out.println("-- Please specify mode: 'server' or 'client'");
            System.out.println("   Example: java -jar distributed-app.jar server");
            System.out.println("   Example: java -jar distributed-app.jar client");
            return;
        }
        
        String mode = args[0].toLowerCase();
        
        if (mode.equals("server") && (config.getServerIp() == null || config.getServerIp().isEmpty())) {
            System.out.println("-- ServerIp is not configured in application.properties");
            return;
        }
        
        System.out.println(" Mode: " + mode);
        if (mode.equals("server")) {
            System.out.println(" Server IP: " + config.getServerIp());
        }
        System.out.println(" Use Sockets: " + config.isUseSockets());
        System.out.println(" Use RabbitMQ: " + config.isUseRabbitMQ());
        
        try {
            if (mode.equals("server")) {
                runServerMode();
            } else if (mode.equals("client")) {
                runClientMode();
            } else {
                System.out.println("-- Invalid mode. Use 'server' or 'client'.");
            }
        } catch (Exception ex) {
            System.out.println("-- Application error: " + ex.getMessage());
            ex.printStackTrace();
        }
    }
    
    private static void runServerMode() throws Exception {
        // Initialize SQLite on server
        SqliteService sqliteService = new SqliteService(config.getSqliteConnectionString());
        sqliteService.initialize();
        sqliteService.insertSampleData();
        System.out.println("++ SQLite database initialized with sample data");
        
        if (config.isUseSockets()) {
            ServerSocket serverSocket = new ServerSocket(config.getSocketPort(), 50, InetAddress.getByName("0.0.0.0"));
            System.out.println(" Starting Socket server on port " + config.getSocketPort() + "...");
            
            ExecutorService executor = Executors.newCachedThreadPool();
            
            executor.submit(() -> {
                while (true) {
                    try {
                        Socket clientSocket = serverSocket.accept();
                        executor.submit(() -> handleSocketClient(clientSocket, sqliteService));
                    } catch (IOException e) {
                        System.out.println("-- Error accepting client: " + e.getMessage());
                    }
                }
            });
            
            System.out.println(" Socket server is running. Press Enter to stop.");
            new Scanner(System.in).nextLine();
            
            serverSocket.close();
            executor.shutdown();
        } else if (config.isUseRabbitMQ()) {
            ensureRabbitMQContainerRunning();
            
            RabbitMQService rabbitMQService = new RabbitMQService(
                "localhost", 5672, "guest", "guest", "employee_data_queue");
            
            System.out.println(" Starting RabbitMQ server at localhost:5672...");
            rabbitMQService.connect();
            System.out.println("++ RabbitMQ server started");
            
            // Generate RSA key pair for key exchange
            encryptionService.generateRSAKeyPair();
            System.out.println("++ RSA key pair generated for key exchange");
            
            // Send public key to client via a separate queue
            RabbitMQService keyExchangeService = new RabbitMQService(
                "localhost", 5672, "guest", "guest", "key_exchange_queue");
            keyExchangeService.connect();
            
            byte[] publicKey = encryptionService.getPublicKey();
            String publicKeyBase64 = Base64.getEncoder().encodeToString(publicKey);
            keyExchangeService.sendMessage(publicKeyBase64);
            System.out.println("++ Public key sent to client");
            
            // Wait for encrypted AES key from client
            CountDownLatch keyReceivedLatch = new CountDownLatch(1);
            RabbitMQService aesKeyReceiveService = new RabbitMQService(
                "localhost", 5672, "guest", "guest", "aes_key_queue");
            aesKeyReceiveService.connect();
            
            aesKeyReceiveService.startConsuming(message -> {
                try {
                    byte[] encryptedAesKey = Base64.getDecoder().decode(message);
                    encryptionService.setEncryptedAESKey(encryptedAesKey);
                    System.out.println("++ AES key received and decrypted");
                    keyReceivedLatch.countDown();
                } catch (Exception e) {
                    System.out.println("-- Error receiving AES key: " + e.getMessage());
                }
            });
            
            // Wait for key exchange to complete
            keyReceivedLatch.await();
            aesKeyReceiveService.close();
            keyExchangeService.close();
            
            // Get data from SQLite
            List<Map<String, Object>> data = sqliteService.getDenormalizedData();
            System.out.println(" Sending " + data.size() + " records via RabbitMQ line by line");
            
            // Send record count
            rabbitMQService.sendMessage(String.valueOf(data.size()));
            
            // Send each record separately (now encrypted with shared AES key)
            for (Map<String, Object> record : data) {
                String encryptedRecord = encryptionService.encryptData(record);
                rabbitMQService.sendMessage(encryptedRecord);
                System.out.println(" Sent record: " + record.get("athlete_first_name") + " " + record.get("athlete_last_name"));
                Thread.sleep(10);
            }
            
            // Send end marker
            rabbitMQService.sendMessage("END_OF_TRANSMISSION");
            System.out.println("++ All records sent via RabbitMQ");
            
            System.out.println(" Server is running. Press Enter to stop.");
            new Scanner(System.in).nextLine();
            
            rabbitMQService.close();
        } else {
            System.out.println("-- No communication method selected. Set UseSockets or UseRabbitMQ to true in application.properties");
        }
    }
    
    private static void handleSocketClient(Socket clientSocket, SqliteService sqliteService) {
        try (clientSocket;
             InputStream input = clientSocket.getInputStream();
             OutputStream output = clientSocket.getOutputStream()) {
            
            // Create new encryption service for this client
            EncryptionService clientEncryption = new EncryptionService();
            
            // Step 1: Generate RSA key pair and send public key to client
            clientEncryption.generateRSAKeyPair();
            byte[] publicKey = clientEncryption.getPublicKey();
            output.write(ByteBuffer.allocate(4).putInt(publicKey.length).array());
            output.write(publicKey);
            output.flush();
            System.out.println("++ Sent RSA public key to client (" + publicKey.length + " bytes)");
            
            // Step 2: Receive encrypted AES key from client
            byte[] aesKeyLengthBuffer = new byte[4];
            readFully(input, aesKeyLengthBuffer);
            int aesKeyLength = ByteBuffer.wrap(aesKeyLengthBuffer).getInt();
            byte[] encryptedAesKey = new byte[aesKeyLength];
            readFully(input, encryptedAesKey);
            clientEncryption.setEncryptedAESKey(encryptedAesKey);
            System.out.println("++ Received and decrypted AES key from client");
            
            // Step 3: Read request from client
            byte[] lengthBuffer = new byte[4];
            readFully(input, lengthBuffer);
            int requestLength = ByteBuffer.wrap(lengthBuffer).getInt();
            byte[] requestBuffer = new byte[requestLength];
            readFully(input, requestBuffer);
            String request = new String(requestBuffer, StandardCharsets.UTF_8);
            System.out.println(" Received request: " + request);
            
            // Get data from SQLite
            List<Map<String, Object>> data = sqliteService.getDenormalizedData();
            System.out.println(" Sending " + data.size() + " records via socket line by line");
            
            // Send record count
            output.write(ByteBuffer.allocate(4).putInt(data.size()).array());
            
            // Send each record separately (encrypted with shared AES key)
            for (Map<String, Object> record : data) {
                String encryptedRecord = clientEncryption.encryptData(record);
                byte[] recordBytes = encryptedRecord.getBytes(StandardCharsets.UTF_8);
                output.write(ByteBuffer.allocate(4).putInt(recordBytes.length).array());
                output.write(recordBytes);
                Thread.sleep(10);
            }
            
            System.out.println("++ All records sent successfully");
        } catch (Exception e) {
            System.out.println("-- Error handling socket request: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    private static void runClientMode() throws Exception {
        // Initialize PostgreSQL on client
        ensurePostgresContainerRunning();
        PostgresService postgresService = new PostgresService(config.getPostgresConnectionString());
        initializePostgresWithRetry(postgresService);
        
        // Clear all tables before starting
        postgresService.clearAllTables();
        System.out.println("++ PostgreSQL database initialized with 9 normalized tables and cleared");
        
        System.out.println(" Checking server accessibility at " + config.getServerIp() + "...");
        
        int serverPort = config.isUseSockets() ? config.getSocketPort() : 5672;
        if (!checkServerPortAccessible(config.getServerIp(), serverPort)) {
            System.out.println("-- Cannot reach the server. Make sure server is running with: java -jar distributed-app.jar server");
            System.out.println("   Server should be accessible at " + config.getServerIp() + ":" + serverPort);
            checkNetworkConnectivity(config.getServerIp());
            return;
        }
        System.out.println("++ Server is reachable");
        
        if (config.isUseSockets()) {
            try (Socket socket = new Socket(config.getServerIp(), config.getSocketPort());
                 InputStream input = socket.getInputStream();
                 OutputStream output = socket.getOutputStream()) {
                
                // Step 1: Receive RSA public key from server
                byte[] publicKeyLengthBuffer = new byte[4];
                readFully(input, publicKeyLengthBuffer);
                int publicKeyLength = ByteBuffer.wrap(publicKeyLengthBuffer).getInt();
                byte[] serverPublicKey = new byte[publicKeyLength];
                readFully(input, serverPublicKey);
                System.out.println("++ Received RSA public key from server (" + publicKeyLength + " bytes)");
                
                // Step 2: Generate AES key and encrypt it with server's public key
                byte[] encryptedAesKey = encryptionService.generateAndEncryptAESKey(serverPublicKey);
                output.write(ByteBuffer.allocate(4).putInt(encryptedAesKey.length).array());
                output.write(encryptedAesKey);
                output.flush();
                System.out.println("++ Sent encrypted AES key to server");
                
                // Step 3: Send request
                String request = "GET_DATA";
                byte[] requestBuffer = request.getBytes(StandardCharsets.UTF_8);
                output.write(ByteBuffer.allocate(4).putInt(requestBuffer.length).array());
                output.write(requestBuffer);
                
                // Read record count
                byte[] countBuffer = new byte[4];
                readFully(input, countBuffer);
                int count = ByteBuffer.wrap(countBuffer).getInt();
                System.out.println(" Expecting " + count + " records");
                
                List<Map<String, Object>> denormalizedData = new ArrayList<>();
                
                // Process each record separately (now decrypted with shared AES key)
                for (int i = 0; i < count; i++) {
                    byte[] recordLengthBuffer = new byte[4];
                    int bytesRead = readFully(input, recordLengthBuffer);
                    if (bytesRead < 4) {
                        System.out.println("-- Connection closed while reading record length");
                        break;
                    }
                    
                    int recordLength = ByteBuffer.wrap(recordLengthBuffer).getInt();
                    
                    byte[] recordBuffer = new byte[recordLength];
                    bytesRead = readFully(input, recordBuffer);
                    if (bytesRead < recordLength) {
                        System.out.println("-- Connection closed while reading record data");
                        break;
                    }
                    
                    String encryptedRecord = new String(recordBuffer, StandardCharsets.UTF_8);
                    @SuppressWarnings("unchecked")
                    Map<String, Object> record = encryptionService.decryptData(encryptedRecord, Map.class);
                    denormalizedData.add(record);
                    
                    System.out.println(" Processed record " + (i + 1) + "/" + count);
                    
                    // Normalize and save current record
                    postgresService.saveNormalizedData(Collections.singletonList(record));
                }
                
                System.out.println("++ Received and normalized " + count + " records into PostgreSQL");
                
                System.out.println("++ Client completed successfully. Press Enter to exit.");
                new Scanner(System.in).nextLine();
            }
        } else if (config.isUseRabbitMQ()) {
            // Step 1: Receive RSA public key from server
            RabbitMQService keyExchangeService = new RabbitMQService(
                config.getServerIp(), 5672, "guest", "guest", "key_exchange_queue");
            keyExchangeService.connect();
            
            CountDownLatch keyReceivedLatch = new CountDownLatch(1);
            final byte[][] serverPublicKey = {null};
            
            keyExchangeService.startConsuming(message -> {
                serverPublicKey[0] = Base64.getDecoder().decode(message);
                System.out.println("++ Received RSA public key from server");
                keyReceivedLatch.countDown();
            });
            
            keyReceivedLatch.await();
            keyExchangeService.close();
            
            // Step 2: Generate AES key and send encrypted to server
            byte[] encryptedAesKey = encryptionService.generateAndEncryptAESKey(serverPublicKey[0]);
            
            RabbitMQService aesKeySendService = new RabbitMQService(
                config.getServerIp(), 5672, "guest", "guest", "aes_key_queue");
            aesKeySendService.connect();
            
            String encryptedAesKeyBase64 = Base64.getEncoder().encodeToString(encryptedAesKey);
            aesKeySendService.sendMessage(encryptedAesKeyBase64);
            System.out.println("++ Sent encrypted AES key to server");
            aesKeySendService.close();
            
            // Small delay to ensure server receives the key
            Thread.sleep(1000);
            
            // Step 3: Connect to data queue and receive encrypted data
            RabbitMQService rabbitMQService = new RabbitMQService(
                config.getServerIp(), 5672, "guest", "guest", "employee_data_queue");
            
            System.out.println(" Connecting to RabbitMQ server at " + config.getServerIp() + ":5672...");
            rabbitMQService.connect();
            System.out.println("++ Connected to RabbitMQ server");
            
            final int[] receivedCount = {0};
            final int[] totalRecords = {0};
            CountDownLatch completionLatch = new CountDownLatch(1);
            
            rabbitMQService.startConsuming(message -> {
                try {
                    // First message - record count
                    if (totalRecords[0] == 0 && message.matches("\\d+")) {
                        totalRecords[0] = Integer.parseInt(message);
                        System.out.println(" Expecting " + totalRecords[0] + " records from RabbitMQ");
                        return;
                    }
                    
                    // End marker
                    if ("END_OF_TRANSMISSION".equals(message)) {
                        System.out.println("++ Received end of transmission marker");
                        completionLatch.countDown();
                        return;
                    }
                    
                    // Process regular record (now decrypted with shared AES key)
                    @SuppressWarnings("unchecked")
                    Map<String, Object> record = encryptionService.decryptData(message, Map.class);
                    
                    // Normalize and save current record
                    postgresService.saveNormalizedData(Collections.singletonList(record));
                    receivedCount[0]++;
                    
                    System.out.println(" Processed record " + receivedCount[0] + "/" + totalRecords[0]);
                    
                    if (receivedCount[0] >= totalRecords[0] && totalRecords[0] > 0) {
                        System.out.println("++ All records processed, waiting for end marker...");
                    }
                } catch (Exception e) {
                    System.out.println("-- Error processing RabbitMQ message: " + e.getMessage());
                    e.printStackTrace();
                }
            });
            
            // Wait for completion
            completionLatch.await();
            
            System.out.println("++ Received and normalized " + receivedCount[0] + " records into PostgreSQL");
            
            rabbitMQService.close();
            
            System.out.println("++ Client completed successfully. Press Enter to exit.");
            new Scanner(System.in).nextLine();
        } else {
            System.out.println("-- No communication method selected. Set UseSockets or UseRabbitMQ to true in application.properties");
        }
    }
    
    // Helper method to read exact number of bytes from input stream
    private static int readFully(InputStream input, byte[] buffer) throws IOException {
        int totalRead = 0;
        int remaining = buffer.length;
        
        while (remaining > 0) {
            int bytesRead = input.read(buffer, totalRead, remaining);
            if (bytesRead == -1) {
                return totalRead; // EOF reached
            }
            totalRead += bytesRead;
            remaining -= bytesRead;
        }
        
        return totalRead;
    }
    
    // Docker and utility methods
    private static void ensureRabbitMQContainerRunning() throws Exception {
        String containerName = "rabbitmq";
        
        if (isContainerRunning(containerName)) {
            System.out.println("++ RabbitMQ container is already running.");
            if (checkRabbitMQConnection()) {
                System.out.println("++ RabbitMQ is responding correctly.");
                return;
            } else {
                System.out.println("  RabbitMQ container is running but not responding, stopping...");
                removeContainer(containerName);
            }
        }
        
        if (containerExists(containerName)) {
            System.out.println(" Starting existing RabbitMQ container...");
            if (startContainer(containerName)) {
                Thread.sleep(10000);
                if (checkRabbitMQConnection()) {
                    System.out.println("++ RabbitMQ started and responding correctly.");
                    return;
                }
            }
            System.out.println("-- Failed to start existing container, recreating...");
            removeContainer(containerName);
        }
        
        System.out.println(" Creating new RabbitMQ container...");
        
        String createCommand = "run -d --name " + containerName + " " +
                             "--hostname rabbitmq-host " +
                             "--network bridge " +
                             "-p 0.0.0.0:5672:5672 " +
                             "-p 0.0.0.0:15672:15672 " +
                             "-e RABBITMQ_DEFAULT_USER=guest " +
                             "-e RABBITMQ_DEFAULT_PASS=guest " +
                             "-e RABBITMQ_DEFAULT_VHOST=/ " +
                             "rabbitmq:3.13-management";
        
        if (!createContainer(containerName, createCommand)) {
            throw new Exception("Failed to create RabbitMQ container");
        }
        
        waitForServiceReady("localhost", 5672, "RabbitMQ", 90);
        Thread.sleep(15000);
        
        if (checkRabbitMQConnection()) {
            System.out.println("++ RabbitMQ container created, started, and responding correctly.");
            System.out.println(" Management interface available at: http://localhost:15672 (guest/guest)");
        } else {
            displayContainerLogs(containerName);
            throw new Exception("RabbitMQ container created but not responding after extended wait.");
        }
    }
    
    private static boolean checkRabbitMQConnection() {
        try {
            RabbitMQService testService = new RabbitMQService("localhost", 5672, "guest", "guest", "test_queue_" + UUID.randomUUID());
            testService.connect();
            testService.close();
            System.out.println("++ RabbitMQ connection test passed.");
            return true;
        } catch (Exception e) {
            System.out.println("-- RabbitMQ connection test failed: " + e.getMessage());
            return false;
        }
    }
    
    private static void ensurePostgresContainerRunning() throws Exception {
        String containerName = "postgres";
        
        if (isContainerRunning(containerName)) {
            System.out.println("++ PostgreSQL container is already running.");
            if (checkPostgresConnection()) {
                System.out.println("++ PostgreSQL is responding correctly.");
                return;
            } else {
                System.out.println("  PostgreSQL container is running but not responding, stopping...");
                removeContainer(containerName);
            }
        }
        
        if (containerExists(containerName)) {
            System.out.println(" Starting existing PostgreSQL container...");
            if (startContainer(containerName)) {
                Thread.sleep(5000);
                if (checkPostgresConnection()) {
                    System.out.println("++ PostgreSQL started and responding correctly.");
                    return;
                }
            }
            System.out.println("-- Failed to start existing container, recreating...");
            removeContainer(containerName);
        }
        
        System.out.println(" Creating new PostgreSQL container...");
        String createCommand = "run -d --name " + containerName + " --network bridge " +
                             "-p 127.0.0.1:" + config.getPostgresHostPort() + ":5432 " +
                             "-e POSTGRES_PASSWORD=" + config.getPostgresPassword() + " " +
                             "-e POSTGRES_DB=" + config.getPostgresDatabase() + " " +
                             "-e POSTGRES_USER=" + config.getPostgresUsername() + " " +
                             "postgres:13";
        
        if (!createContainer(containerName, createCommand)) {
            throw new Exception("Failed to create PostgreSQL container");
        }
        
        waitForServiceReady("127.0.0.1", config.getPostgresHostPort(), "PostgreSQL", 90);
        Thread.sleep(10000);
        
        if (!checkPostgresConnection()) {
            throw new Exception("PostgreSQL container created but not responding.");
        } else {
            System.out.println("++ PostgreSQL container created, started, and responding correctly.");
        }
    }
    
    private static boolean checkPostgresConnection() {
        try (Connection conn = DriverManager.getConnection(config.getPostgresConnectionString());
             Statement stmt = conn.createStatement()) {
            stmt.executeQuery("SELECT 1");
            System.out.println("++ PostgreSQL connection test passed.");
            return true;
        } catch (Exception e) {
            System.out.println("-- PostgreSQL connection test failed: " + e.getMessage());
            return false;
        }
    }
    
    private static boolean checkServerPortAccessible(String serverIp, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(serverIp, port), 5000);
            System.out.println("++ Port " + port + " on " + serverIp + " is accessible.");
            return true;
        } catch (Exception e) {
            System.out.println("-- Port " + port + " on " + serverIp + " is not accessible.");
            return false;
        }
    }
    
    private static void checkNetworkConnectivity(String serverIp) {
        try {
            System.out.println("🔍 Checking basic network connectivity to " + serverIp + "...");
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(serverIp, 80), 3000);
                System.out.println("++ Basic network connectivity to " + serverIp + " is OK");
            }
        } catch (Exception e) {
            System.out.println("-- Cannot reach " + serverIp + " at all - check network/firewall");
        }
    }
    
    private static void initializePostgresWithRetry(PostgresService postgresService) throws Exception {
        int maxRetries = 3;
        int attempt = 0;
        
        while (attempt < maxRetries) {
            attempt++;
            try {
                System.out.println("🔧 Attempting to initialize PostgreSQL (Attempt " + attempt + "/" + maxRetries + ")...");
                postgresService.initialize();
                System.out.println("++ PostgreSQL initialized successfully on attempt.");
                return;
            } catch (Exception e) {
                System.out.println("-- Error initializing PostgreSQL (attempt " + attempt + "/" + maxRetries + "): " + e.getMessage());
                if (attempt == maxRetries) {
                    System.out.println(" Recreating PostgreSQL container...");
                    recreatePostgresContainer();
                    try {
                        postgresService.initialize();
                        System.out.println("++ PostgreSQL initialized successfully after container recreation.");
                        return;
                    } catch (Exception finalEx) {
                        System.out.println("-- Final error initializing PostgreSQL after recreation: " + finalEx.getMessage());
                        throw finalEx;
                    }
                } else {
                    System.out.println("⏳ Retrying in 5 seconds...");
                    Thread.sleep(5000);
                }
            }
        }
    }
    
    private static void recreatePostgresContainer() throws Exception {
        removeContainer("postgres");
        Thread.sleep(2000);
        ensurePostgresContainerRunning();
    }
    
    private static boolean containerExists(String containerName) {
        try {
            Process process = Runtime.getRuntime().exec(new String[]{
                "docker", "ps", "-a", "--filter", "name=" + containerName, "--format", "{{.Names}}"
            });
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String output = reader.readLine();
            process.waitFor();
            return containerName.equals(output);
        } catch (Exception e) {
            System.out.println(" Error checking if container " + containerName + " exists: " + e.getMessage());
            return false;
        }
    }
    
    private static boolean isContainerRunning(String containerName) {
        try {
            Process process = Runtime.getRuntime().exec(new String[]{
                "docker", "ps", "--filter", "name=" + containerName, "--filter", "status=running", "--format", "{{.Names}}"
            });
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String output = reader.readLine();
            process.waitFor();
            return containerName.equals(output);
        } catch (Exception e) {
            System.out.println(" Error checking if container " + containerName + " is running: " + e.getMessage());
            return false;
        }
    }
    
    private static boolean startContainer(String containerName) {
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"docker", "start", containerName});
            int exitCode = process.waitFor();
            return exitCode == 0;
        } catch (Exception e) {
            System.out.println(" Exception starting container: " + e.getMessage());
            return false;
        }
    }
    
    private static boolean removeContainer(String containerName) {
        try {
            if (isContainerRunning(containerName) || containerExists(containerName)) {
                Process stopProcess = Runtime.getRuntime().exec(new String[]{"docker", "stop", containerName});
                stopProcess.waitFor();
                
                Process rmProcess = Runtime.getRuntime().exec(new String[]{"docker", "rm", containerName});
                int exitCode = rmProcess.waitFor();
                return exitCode == 0;
            }
            return true;
        } catch (Exception e) {
            System.out.println(" Exception removing container: " + e.getMessage());
            return false;
        }
    }
    
    private static boolean createContainer(String containerName, String createCommand) {
        try {
            String[] cmdArray = ("docker " + createCommand).split(" ");
            Process process = Runtime.getRuntime().exec(cmdArray);
            int exitCode = process.waitFor();
            
            if (exitCode != 0) {
                BufferedReader errorReader = new BufferedReader(new InputStreamReader(process.getErrorStream()));
                String line;
                while ((line = errorReader.readLine()) != null) {
                    System.out.println("-- " + line);
                }
                return false;
            }
            return true;
        } catch (Exception e) {
            System.out.println(" Exception creating container: " + e.getMessage());
            return false;
        }
    }
    
    private static void waitForServiceReady(String host, int port, String serviceName, int timeoutSeconds) throws Exception {
        System.out.println("⏳ Waiting for " + serviceName + " on " + host + ":" + port + " (timeout: " + timeoutSeconds + "s)...");
        
        long start = System.currentTimeMillis();
        long timeout = timeoutSeconds * 1000L;
        
        while (System.currentTimeMillis() - start < timeout) {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(host, port), 1000);
                System.out.println("++ " + serviceName + " is ready on " + host + ":" + port);
                return;
            } catch (Exception e) {
                // Ignore, service not ready yet
            }
            Thread.sleep(1000);
        }
        
        throw new Exception(serviceName + " did not become ready within " + timeoutSeconds + " seconds.");
    }
    
    private static void displayContainerLogs(String containerName) {
        try {
            System.out.println("📋 Container logs for " + containerName + ":");
            Process process = Runtime.getRuntime().exec(new String[]{"docker", "logs", containerName, "--tail", "20"});
            
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                System.out.println(line);
            }
            
            BufferedReader errorReader = new BufferedReader(new InputStreamReader(process.getErrorStream()));
            while ((line = errorReader.readLine()) != null) {
                System.out.println("STDERR: " + line);
            }
            
            process.waitFor();
        } catch (Exception e) {
            System.out.println(" Exception reading logs: " + e.getMessage());
        }
    }
    
    private static boolean isDockerRunning() {
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"docker", "version", "--format", "json"});
            int exitCode = process.waitFor();
            return exitCode == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
