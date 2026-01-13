# DistributedApp - Java Version

A distributed application demonstrating client-server communication using Sockets or RabbitMQ, with data encryption and database normalization.

## Overview

This application demonstrates:
- **Server Mode**: Uses SQLite to store denormalized employee data and sends it to clients
- **Client Mode**: Receives data from server, normalizes it, and stores in PostgreSQL
- **Communication**: Supports both TCP Sockets and RabbitMQ message queue
- **Security**: RSA + AES hybrid encryption for data transmission
- **Docker Integration**: Automatically manages PostgreSQL and RabbitMQ containers

## Architecture

### Server Side
- **Database**: SQLite (denormalized data - single table)
- **Communication**: TCP Sockets or RabbitMQ
- **Encryption**: Encrypts data before transmission

### Client Side
- **Database**: PostgreSQL (normalized data - 3 tables: Departments, Employees, EmployeeDepartment)
- **Communication**: Receives encrypted data via Sockets or RabbitMQ
- **Processing**: Decrypts and normalizes data into relational structure

## Prerequisites

- **Java 17** or higher
- **Maven 3.6+**
- **Docker** (running and accessible)
- Network connectivity between server and client machines (if running on different hosts)

## Project Structure

```
distributed-app/
├── pom.xml
├── README.md
├── src/
│   └── main/
│       ├── java/
│       │   └── com/
│       │       └── distributedapp/
│       │           ├── Program.java
│       │           ├── config/
│       │           │   └── ApplicationConfig.java
│       │           ├── models/
│       │           │   ├── Department.java
│       │           │   ├── Employee.java
│       │           │   ├── EmployeeDepartment.java
│       │           │   └── EncryptedMessage.java
│       │           └── services/
│       │               ├── EncryptionService.java
│       │               ├── PostgresService.java
│       │               ├── RabbitMQService.java
│       │               └── SqliteService.java
│       └── resources/
│           └── application.properties
└── company.db (created at runtime)
```

## Configuration

Edit `src/main/resources/application.properties`:

```properties
# Server Configuration
server.ip=10.84.11.173          # IP address of the server machine
use.sockets=true                 # Use TCP Sockets (true/false)
use.rabbitmq=false              # Use RabbitMQ (true/false)
socket.port=13000               # Port for socket communication

# PostgreSQL Configuration (Client)
postgres.host=localhost
postgres.host.port=5433
postgres.container.port=5432
postgres.database=company
postgres.username=postgres
postgres.password=postgres

# SQLite Configuration (Server)
sqlite.connection.string=jdbc:sqlite:company.db
```

**Important**: Set either `use.sockets=true` OR `use.rabbitmq=true`, not both.

## Building the Application

```bash
# Clean and build
mvn clean package

# This creates: target/distributed-app-1.0.0.jar
```

## Running the Application

### Server Mode

Run on the server machine:

```bash
java -jar target/distributed-app-1.0.0.jar server
```

The server will:
1. Check if Docker is running
2. Initialize SQLite database with sample data
3. Start listening for client connections (Socket) or prepare RabbitMQ messages
4. Wait for clients to connect

**Socket Mode**: Listens on port 13000 (configurable)
**RabbitMQ Mode**: Automatically creates and manages RabbitMQ Docker container

### Client Mode

Run on the client machine:

```bash
java -jar target/distributed-app-1.0.0.jar client
```

The client will:
1. Check if Docker is running
2. Create/start PostgreSQL Docker container
3. Initialize PostgreSQL with normalized schema (3 tables)
4. Connect to server and receive encrypted data
5. Decrypt and normalize data into PostgreSQL
6. Display results

## Communication Methods

### 1. TCP Sockets (Default)

**Configuration**:
```properties
use.sockets=true
use.rabbitmq=false
```

**Features**:
- Direct TCP connection between client and server
- Server listens on configurable port (default: 13000)
- Binary protocol with length-prefixed messages
- Suitable for LAN environments

**Firewall Requirements**:
- Server must allow incoming connections on socket port (13000)
- Client must be able to reach server IP on that port

### 2. RabbitMQ Message Queue

**Configuration**:
```properties
use.sockets=false
use.rabbitmq=true
```

**Features**:
- Message queue-based communication
- Automatic RabbitMQ container management
- Asynchronous message processing
- Better for unreliable networks

**Requirements**:
- Server runs RabbitMQ on localhost:5672
- Client connects to server's RabbitMQ instance
- Management UI available at http://localhost:15672 (guest/guest)

## Docker Containers

The application automatically manages Docker containers:

### PostgreSQL (Client Side)
- **Image**: postgres:13
- **Port**: 127.0.0.1:5433 → 5432
- **Database**: company
- **User**: postgres
- **Password**: postgres

### RabbitMQ (Server Side - if using RabbitMQ)
- **Image**: rabbitmq:3.13-management
- **Ports**: 
  - 5672 (AMQP)
  - 15672 (Management UI)
- **Credentials**: guest/guest

## Database Schema

### SQLite (Server - Denormalized)

```sql
CREATE TABLE Employees (
    Id INTEGER PRIMARY KEY AUTOINCREMENT,
    FirstName TEXT NOT NULL,
    LastName TEXT NOT NULL,
    Email TEXT NOT NULL UNIQUE,
    Phone TEXT NOT NULL,
    Salary REAL NOT NULL,
    Position TEXT NOT NULL,
    HireDate TEXT NOT NULL,
    DepartmentName TEXT NOT NULL,
    DepartmentCode TEXT NOT NULL,
    DepartmentLocation TEXT NOT NULL,
    ManagerName TEXT NOT NULL,
    DepartmentBudget REAL NOT NULL
);
```

### PostgreSQL (Client - Normalized)

```sql
-- Departments table
CREATE TABLE Departments (
    Id SERIAL PRIMARY KEY,
    Name VARCHAR(255) NOT NULL,
    Code VARCHAR(50) UNIQUE NOT NULL,
    Location VARCHAR(255),
    ManagerName VARCHAR(255),
    Budget DECIMAL(15,2) DEFAULT 0
);

-- Employees table
CREATE TABLE Employees (
    Id SERIAL PRIMARY KEY,
    FirstName VARCHAR(100) NOT NULL,
    LastName VARCHAR(100) NOT NULL,
    Email VARCHAR(255) UNIQUE NOT NULL,
    Phone VARCHAR(20),
    Salary DECIMAL(10,2),
    Position VARCHAR(100),
    HireDate TIMESTAMP NOT NULL
);

-- Many-to-many relationship table
CREATE TABLE EmployeeDepartment (
    Id SERIAL PRIMARY KEY,
    EmployeeId INTEGER REFERENCES Employees(Id) ON DELETE CASCADE,
    DepartmentId INTEGER REFERENCES Departments(Id) ON DELETE CASCADE,
    AssignmentDate TIMESTAMP NOT NULL,
    IsActive BOOLEAN DEFAULT true,
    UNIQUE(EmployeeId, DepartmentId)
);
```

## Security

### Encryption

The application uses hybrid encryption:

1. **RSA 2048-bit**: For encrypting AES keys
2. **AES 256-bit CBC**: For encrypting actual data
3. **Random IV**: Generated for each encryption operation

### Encryption Flow

1. Data is serialized to JSON
2. Random AES key is generated
3. Data is encrypted with AES-CBC
4. AES key is encrypted with RSA public key
5. Encrypted data, encrypted key, and IV are transmitted
6. Receiver decrypts AES key with RSA private key
7. Data is decrypted with AES key
8. JSON is deserialized back to objects

## Troubleshooting

### Docker Not Running
```
-- Docker is not running or not installed. Please start Docker and try again.
```
**Solution**: Start Docker Desktop or Docker daemon

### Cannot Reach Server
```
-- Cannot reach the server. Make sure server is running
```
**Solution**: 
- Verify server is running in server mode
- Check firewall settings
- Verify `server.ip` in application.properties
- Test connectivity: `telnet <server-ip> 13000`

### PostgreSQL Connection Failed
```
-- PostgreSQL connection test failed
```
**Solution**:
- Application will automatically recreate container
- Check Docker logs: `docker logs postgres`
- Verify port 5433 is not in use

### RabbitMQ Connection Failed
```
-- RabbitMQ connection test failed
```
**Solution**:
- Application will automatically recreate container
- Check Docker logs: `docker logs rabbitmq`
- Wait 15-20 seconds for RabbitMQ to fully start
- Verify ports 5672 and 15672 are not in use

## Sample Output

### Server (Socket Mode)
```
 Starting DistributedApp...
 Mode: server
 Server IP: 10.84.11.173
 Use Sockets: true
 Use RabbitMQ: false
++ SQLite database initialized with sample data
 Starting Socket server on port 13000...
 Socket server is running. Press Enter to stop.
 Received request: GET_DATA
 Sending 4 records via socket line by line
++ All records sent successfully
```

### Client (Socket Mode)
```
 Starting DistributedApp...
 Mode: client
 Use Sockets: true
 Use RabbitMQ: false
++ PostgreSQL container is already running.
++ PostgreSQL is responding correctly.
++ PostgreSQL database initialized with 3 normalized tables
 Checking server accessibility at 10.84.11.173...
++ Port 13000 on 10.84.11.173 is accessible.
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

## Development

### Building from Source

```bash
# Clone repository
git clone <repository-url>
cd distributed-app

# Build
mvn clean package

# Run tests (if any)
mvn test
```

### Dependencies

- **PostgreSQL JDBC**: 42.7.1
- **SQLite JDBC**: 3.44.1.0
- **RabbitMQ Client**: 5.20.0
- **Gson**: 2.10.1
- **SLF4J**: 2.0.9

## License

This project is provided as-is for educational and demonstration purposes.

## Comparison with C# Version

This Java version is a complete rewrite of the original C# application with equivalent functionality:

| Feature | C# Version | Java Version |
|---------|-----------|--------------|
| Language | C# (.NET 8.0) | Java 17 |
| Build Tool | .csproj | Maven (pom.xml) |
| Configuration | appsettings.json | application.properties |
| JSON Library | System.Text.Json | Gson |
| Database Drivers | Npgsql, Microsoft.Data.Sqlite | PostgreSQL JDBC, SQLite JDBC |
| RabbitMQ Client | RabbitMQ.Client | amqp-client |
| Encryption | Built-in .NET crypto | Java Cryptography Architecture (JCA) |
| Async/Await | async/await | CompletableFuture, ExecutorService |

Both versions provide identical functionality and can interoperate if encryption keys are shared.
