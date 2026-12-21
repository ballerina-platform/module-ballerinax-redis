## Overview

[Redis](https://redis.io/) is an open-source, in-memory data structure store that can be used as a database, cache, and message broker. It supports various data structures such as strings, hashes, lists, sets, and more.

The Redis connector offers APIs to connect to Redis servers and manipulate key-value data, providing functionality to utilize Redis both as a database and cache. It is compatible with Redis server versions up to 7.2.x.

### Key Features

- In-memory data storage for high-performance access
- Support for various data structures (Strings, Hashes, Lists, Sets, etc.)
- Efficient connection management and pooling
- Support for complex Redis operations and commands
- GraalVM compatible for native image builds

## Setup guide

To use the Redis connector, you need to have a Redis server running and accessible. For that, you can either install
Redis locally or use a cloud-based Redis service.

### Setting up a Redis server locally

#### Step 1: Install Redis server
1. Download and install Redis from the [official website](https://redis.io/download/).

2. Follow the installation instructions based on your operating system.

#### Step 2: Start Redis server
To start the Redis server, open a terminal and execute the following command.

```bash
redis-server
```

#### Step 3: Verify Redis connectivity
After starting the Redis server, you can verify the connectivity using the Redis CLI.
Open a new terminal and execute the following command.

```bash
redis-cli ping
```

If the server is running, you will receive a response of `"PONG"`.

### Setting up a cloud-based Redis service

Several cloud providers offer managed Redis services. Some of the popular ones are:

1. **Redis Labs:** [Redis Labs](https://redis.com/) offers Redis Enterprise Cloud, a fully-managed Redis service in the cloud.
2. **Amazon ElastiCache:** Amazon Web Services provides [ElastiCache](https://aws.amazon.com/elasticache/), a managed Redis service for deploying, operating, and scaling Redis in the AWS Cloud.
3. **Google Cloud Memorystore:** Google Cloud offers [Memorystore](https://cloud.google.com/memorystore?hl=en) for Redis, a fully-managed Redis service on Google Cloud Platform.
4. **Microsoft Azure Cache for Redis:** [Azure Cache for Redis](https://azure.microsoft.com/en-us/products/cache) is a fully-managed Redis service provided by Microsoft Azure.

Choose the hosting solution that best fits your requirements and proceed with its setup instructions.

## Quickstart

To use the `redis` connector in your Ballerina application, follow the steps below:

### Step 1: Import the module

Import the `redis` module.

```ballerina
import ballerinax/redis;
```

### Step 2: Instantiate a new connector

Create a `redis:ConnectionConfig` instance by giving the Redis server configuration and
initialize the Ballerina Redis client using it.

```ballerina
redis:Client redis = check new (
    connection = {
        host: "localhost",
        port: 6379
    }
);
```

### Step 3: Invoke the connector operation

Now, you can use the available connector operations to interact with Redis.

#### Set a key-value pair

```ballerina
check redis->set("key", "value");
```

#### Get value by key

```ballerina
string value = check redis->get("key");
```

#### Add an entry to a stream and handle it

```ballerina
string id = check redis->xAdd("orders", {"item": "book", "quantity": "1"});
```

```ballerina
listener redis:Listener orderListener = check new (
    streams = "orders",
    groupName = "billing",
    consumerName = "billing-1"
);

service redis:Service on orderListener {
    remote function onStreamEntries(redis:StreamEntry[] entries) returns error? {
        // The entries are acknowledged when this returns without an error
    }
}
```

### Step 4: Run the Ballerina application

Save the changes and run the Ballerina application using the following command.

```bash
bal run
```

## Examples

The Redis connector provides practical examples illustrating usage in various scenarios.
Explore these [examples](https://github.com/ballerina-platform/module-ballerinax-redis/tree/master/examples/) covering common Redis operations.

1. [Cache management](https://github.com/ballerina-platform/module-ballerinax-redis/tree/master/examples/cache-management) - Implement caching using Redis to improve application performance.

2. [Session management](https://github.com/ballerina-platform/module-ballerinax-redis/tree/master/examples/session-management) - Use Redis to manage user sessions efficiently.

3. [Rate limiting](https://github.com/ballerina-platform/module-ballerinax-redis/tree/master/examples/rate-limiting) - Implement rate limiting for API endpoints using Redis.
