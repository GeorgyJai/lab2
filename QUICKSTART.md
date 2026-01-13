# Quick Start Guide

## Prerequisites Check

Before running the application, ensure you have:

1. **Java 17+** installed
   ```bash
   java -version
   ```

2. **Maven 3.6+** installed
   ```bash
   mvn -version
   ```

3. **Docker** running
   ```bash
   docker version
   ```

## Build

```bash
mvn package -DskipTests
```

This creates: `target/distributed-app-1.0.0.jar`

## Configuration

Edit `src/main/resources/application.properties`:

```properties
# IMPORTANT: Set your server IP address here
server.ip=10.84.11.173

# Choose communication method (set ONE to true)
use.sockets=true
use.rabbitmq=false
```

## Running

### Option 1: Socket Communication (Recommended for LAN)

**On Server Machine:**
```bash
java -jar target/distributed-app-1.0.0.jar server
```

**On Client Machine:**
```bash
# Make sure server.ip in application.properties points to server
java -jar target/distributed-app-1.0.0.jar client
```

### Option 2: RabbitMQ Communication

**Configuration:**
```properties
use.sockets=false
use.rabbitmq=true
```

**On Server Machine:**
```bash
java -jar target/distributed-app-1.0.0.jar server
```

**On Client Machine:**
```bash
java -jar target/distributed-app-1.0.0.jar client
```

## Expected Output

### Server
```
 Starting DistributedApp...
 Mode: server
++ SQLite database initialized with sample data
 Starting Socket server on port 13000...
 Socket server is running. Press Enter to stop.
```

### Client
```
 Starting DistributedApp...
 Mode: client
++ PostgreSQL database initialized with 3 normalized tables
++ Server is reachable
 Expecting 4 records
 Processed record 1/4
 Processed record 2/4
 Processed record 3/4
 Processed record 4/4
++ Received and normalized data into 3 departments
    IT: 2 employees
     👤 John Doe - Developer
     👤 Bob Brown - Director
    HR: 1 employees
     👤 Jane Smith - Manager
    Finance: 1 employees
     👤 Alice Johnson - Analyst
++ Client completed successfully. Press Enter to exit.
```

## Troubleshooting

### "Docker is not running"
- Start Docker Desktop (Windows/Mac) or Docker daemon (Linux)

### "Cannot reach the server"
- Verify server is running
- Check firewall allows port 13000 (for sockets) or 5672 (for RabbitMQ)
- Verify `server.ip` in application.properties is correct
- Test: `telnet <server-ip> 13000`

### Build fails with "Failed to delete target"
- Close any IDEs or terminals that might have files open
- Run: `mvn package -DskipTests` (without clean)

### Port already in use
- PostgreSQL: Change `postgres.host.port` in application.properties
- RabbitMQ: Stop existing RabbitMQ: `docker stop rabbitmq`
- Sockets: Change `socket.port` in application.properties

## Testing Locally

You can test both server and client on the same machine:

1. **Terminal 1 (Server):**
   ```bash
   java -jar target/distributed-app-1.0.0.jar server
   ```

2. **Terminal 2 (Client):**
   ```bash
   # Set server.ip=localhost in application.properties
   java -jar target/distributed-app-1.0.0.jar client
   ```

## Docker Containers

The application automatically manages these containers:

- **postgres** - PostgreSQL database (client side)
- **rabbitmq** - RabbitMQ message broker (server side, if using RabbitMQ)

View containers:
```bash
docker ps
```

Stop containers:
```bash
docker stop postgres rabbitmq
docker rm postgres rabbitmq
```

## Next Steps

- Read the full [README.md](README.md) for detailed documentation
- Modify sample data in `SqliteService.java`
- Customize database schemas in service classes
- Adjust encryption settings in `EncryptionService.java`
