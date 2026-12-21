/*
 * Copyright (c) 2023 WSO2 LLC. (http://www.wso2.org)
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.ballerina.lib.redis.connection;

import io.ballerina.lib.redis.config.CertKey;
import io.ballerina.lib.redis.config.ConnectionConfig;
import io.ballerina.lib.redis.config.ConnectionParams;
import io.ballerina.lib.redis.config.ConnectionURI;
import io.ballerina.lib.redis.config.KeepAliveConfig;
import io.ballerina.lib.redis.config.KeyStore;
import io.ballerina.lib.redis.config.Options;
import io.ballerina.lib.redis.config.SecureSocket;
import io.ballerina.lib.redis.config.TrustStore;
import io.ballerina.lib.redis.exceptions.RedisConnectorException;
import io.lettuce.core.AbstractRedisClient;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisConnectionStateListener;
import io.lettuce.core.RedisURI;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.SslOptions;
import io.lettuce.core.TimeoutOptions;
import io.lettuce.core.api.StatefulConnection;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.BaseRedisCommands;
import io.lettuce.core.api.sync.RedisCommands;
import io.lettuce.core.api.sync.RedisHashCommands;
import io.lettuce.core.api.sync.RedisKeyCommands;
import io.lettuce.core.api.sync.RedisListCommands;
import io.lettuce.core.api.sync.RedisSetCommands;
import io.lettuce.core.api.sync.RedisSortedSetCommands;
import io.lettuce.core.api.sync.RedisStreamCommands;
import io.lettuce.core.api.sync.RedisStringCommands;
import io.lettuce.core.cluster.ClusterClientOptions;
import io.lettuce.core.cluster.RedisClusterClient;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;
import io.lettuce.core.cluster.api.sync.RedisAdvancedClusterCommands;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.support.ConnectionPoolSupport;
import org.apache.commons.pool2.impl.GenericObjectPool;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;

import java.io.File;
import java.time.Duration;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Connection manager implementation for Redis connections.
 *
 * @param <K> Type of the Key
 * @param <V> Type of the Value
 * @since 2.6.0
 */
public class RedisConnectionManager<K, V> {

    // Effectively unbounded, but positive: commons-pool2 2.12+ busy-spins in create() with a negative max wait
    private static final Duration POOL_MAX_WAIT = Duration.ofDays(365L * 100);

    // Lettuce connection objects
    private AbstractRedisClient client;
    private Duration commandTimeout;
    private RedisCommands<K, V> redisCommands;
    private RedisAdvancedClusterCommands<K, V> redisClusterCommands;
    private GenericObjectPool<StatefulConnection<K, V>> objectPool;
    private final RedisCodec<K, V> codec;
    private boolean isClusterConnection;
    private boolean poolingEnabled;

    // Command executors
    private RedisConnectionCommandExecutor connectionCommandExecutor;
    private RedisStringCommandExecutor stringCommandExecutor;
    private RedisKeyCommandExecutor keyCommandExecutor;
    private RedisHashCommandExecutor hashCommandExecutor;
    private RedisSetCommandExecutor setCommandExecutor;
    private RedisListCommandsExecutor listCommandsExecutor;
    private RedisSortedSetCommandExecutor sortedSetCommandExecutor;
    private RedisStreamCommandExecutor streamCommandExecutor;

    public RedisConnectionManager(RedisCodec<K, V> codec) {
        this.codec = codec;
    }

    /**
     * Initializes a Redis client with the provided options.
     *
     * @param connectionConfig Redis connection configurations
     * @param stateListener    listener notified when a connection to the server is established or lost
     */
    public void init(ConnectionConfig connectionConfig, RedisConnectionStateListener stateListener)
            throws RedisConnectorException {
        this.isClusterConnection = connectionConfig.isClusterConnection();
        this.poolingEnabled = connectionConfig.poolingEnabled();
        if (isClusterConnection) {
            setRedisClusterCommands(connectionConfig, stateListener);
        } else {
            setRedisStandaloneCommands(connectionConfig, stateListener);
        }

        // TODO: Add support for executing commands in async mode/ reactive mode?
    }

    public RedisConnectionCommandExecutor getConnectionCommandExecutor() {
        if (connectionCommandExecutor == null) {
            connectionCommandExecutor = new RedisConnectionCommandExecutor(this);
        }
        return connectionCommandExecutor;
    }

    public RedisStringCommandExecutor getStringCommandExecutor() {
        if (stringCommandExecutor == null) {
            stringCommandExecutor = new RedisStringCommandExecutor(this);
        }
        return stringCommandExecutor;
    }

    public RedisKeyCommandExecutor getKeyCommandExecutor() {
        if (keyCommandExecutor == null) {
            keyCommandExecutor = new RedisKeyCommandExecutor(this);
        }
        return keyCommandExecutor;
    }

    public RedisHashCommandExecutor getHashCommandExecutor() {
        if (hashCommandExecutor == null) {
            hashCommandExecutor = new RedisHashCommandExecutor(this);
        }
        return hashCommandExecutor;
    }

    public RedisSetCommandExecutor getSetCommandExecutor() {
        if (setCommandExecutor == null) {
            setCommandExecutor = new RedisSetCommandExecutor(this);
        }
        return setCommandExecutor;
    }

    public RedisListCommandsExecutor getListCommandExecutor() {
        if (listCommandsExecutor == null) {
            listCommandsExecutor = new RedisListCommandsExecutor(this);
        }
        return listCommandsExecutor;
    }

    public RedisSortedSetCommandExecutor getSortedSetCommandExecutor() {
        if (sortedSetCommandExecutor == null) {
            sortedSetCommandExecutor = new RedisSortedSetCommandExecutor(this);
        }
        return sortedSetCommandExecutor;
    }

    public RedisStreamCommandExecutor getStreamCommandExecutor() {
        if (streamCommandExecutor == null) {
            streamCommandExecutor = new RedisStreamCommandExecutor(this);
        }
        return streamCommandExecutor;
    }

    public BaseRedisCommands<K, V> getConnectionCommandConnection() throws RedisConnectorException {
        return isClusterConnection() ? getRedisClusterCommands() : getRedisCommands();
    }

    public RedisStringCommands<K, V> getStringCommandConnection() throws RedisConnectorException {
        return isClusterConnection() ? getRedisClusterCommands() : getRedisCommands();
    }

    public RedisListCommands<K, V> getListCommandConnection() throws RedisConnectorException {
        return isClusterConnection() ? getRedisClusterCommands() : getRedisCommands();
    }

    public RedisSetCommands<K, V> getSetCommandConnection() throws RedisConnectorException {
        return isClusterConnection() ? getRedisClusterCommands() : getRedisCommands();
    }

    public RedisSortedSetCommands<K, V> getSortedSetCommandConnection() throws RedisConnectorException {
        return isClusterConnection() ? getRedisClusterCommands() : getRedisCommands();
    }

    public RedisHashCommands<K, V> getHashCommandConnection() throws RedisConnectorException {
        return isClusterConnection() ? getRedisClusterCommands() : getRedisCommands();
    }

    public RedisKeyCommands<K, V> getKeyCommandConnection() throws RedisConnectorException {
        return isClusterConnection() ? getRedisClusterCommands() : getRedisCommands();
    }

    public RedisStreamCommands<K, V> getStreamCommandConnection() throws RedisConnectorException {
        return isClusterConnection() ? getRedisClusterCommands() : getRedisCommands();
    }

    /**
     * Opens a connection of its own, for commands that block and would hold back every other command on a shared one.
     *
     * @return the stream commands of the new connection
     */
    public RedisStreamCommands<K, V> openStreamCommandConnection() {
        return isClusterConnection ? ((RedisClusterClient) client).connect(codec).sync()
                : ((RedisClient) client).connect(codec).sync();
    }

    /**
     * Returns the time after which a command fails when the server does not reply. Zero means it never does.
     *
     * @return the command timeout
     */
    public Duration getCommandTimeout() {
        return commandTimeout;
    }

    /**
     * Closes every connection and releases the threads of the client.
     */
    public void shutdown() {
        if (client != null) {
            client.shutdown();
        }
    }

    /**
     * Returns {@link RedisCommands}, an interface for Redis commands available on a Redis instance.
     *
     * @return a {@link RedisCommands} instance
     */
    public RedisCommands<K, V> getRedisCommands() throws RedisConnectorException {
        if (poolingEnabled) {
            return ((StatefulRedisConnection<K, V>) getStatefulRedisConnectionFromPool()).sync();
        }
        return redisCommands;
    }

    /**
     * Returns {@link RedisAdvancedClusterCommands}, an interface for Redis commands available on a Redis Cluster.
     *
     * @return a {@link RedisAdvancedClusterCommands} instance
     */
    public RedisAdvancedClusterCommands<K, V> getRedisClusterCommands() throws RedisConnectorException {
        if (poolingEnabled) {
            return ((StatefulRedisClusterConnection<K, V>) getStatefulRedisConnectionFromPool()).sync();
        }
        return redisClusterCommands;
    }

    /**
     * Returns whether the connection made by the connection manager is a cluster connection.
     *
     * @return boolean true/false
     */
    public boolean isClusterConnection() {
        return isClusterConnection;
    }

    /**
     * Returns whether the connection made by the connection manager is a pooled connection.
     *
     * @return boolean true/false
     */
    public boolean isPoolingEnabled() {
        return poolingEnabled;
    }

    public void closeConnectionPool() {
        objectPool.close();
    }

    /**
     * Returns the URI of the server a configuration points to.
     *
     * @param connectionConfig Redis connection configurations
     * @return the server URI
     */
    public static RedisURI resolveUri(ConnectionConfig connectionConfig) throws RedisConnectorException {
        if (connectionConfig instanceof ConnectionURI uriConfig) {
            return RedisURI.create(uriConfig.uri());
        } else if (connectionConfig instanceof ConnectionParams connectionParams) {
            return constructRedisUri(connectionParams);
        } else {
            throw new RedisConnectorException("Invalid connection configuration provided");
        }
    }

    private void setRedisStandaloneCommands(ConnectionConfig connectionConfig,
                                            RedisConnectionStateListener stateListener)
            throws RedisConnectorException {
        RedisURI redisURI = resolveUri(connectionConfig);
        commandTimeout = redisURI.getTimeout();
        RedisClient redisClient = initializeClient(connectionConfig, redisURI);
        redisClient.addListener(stateListener);
        client = redisClient;
        if (poolingEnabled) {
            Supplier<StatefulConnection<K, V>> supplier = () -> redisClient.connect(codec);
            objectPool = ConnectionPoolSupport.createGenericObjectPool(supplier, createPoolConfig());
            // this is to foresee any connection issues, when pooling is enabled
            testConnectionPool();
        } else {
            StatefulRedisConnection<K, V> statefulRedisConnection = redisClient.connect(codec);
            redisCommands = statefulRedisConnection.sync();
        }
    }

    private void setRedisClusterCommands(ConnectionConfig connectionConfig,
                                         RedisConnectionStateListener stateListener)
            throws RedisConnectorException {
        RedisURI redisURI = resolveUri(connectionConfig);
        commandTimeout = redisURI.getTimeout();
        RedisClusterClient redisClusterClient = initializeClusterClient(connectionConfig, redisURI);
        redisClusterClient.addListener(stateListener);
        client = redisClusterClient;
        if (poolingEnabled) {
            Supplier<StatefulConnection<K, V>> supplier = () -> redisClusterClient.connect(codec);
            objectPool = ConnectionPoolSupport.createGenericObjectPool(supplier, createPoolConfig());
            // this is to foresee any connection issues, when pooling is enabled
            testConnectionPool();
        } else {
            redisClusterCommands = redisClusterClient.connect(codec).sync();
        }
    }

    private static <T> GenericObjectPoolConfig<T> createPoolConfig() {
        GenericObjectPoolConfig<T> poolConfig = new GenericObjectPoolConfig<>();
        poolConfig.setMaxWait(POOL_MAX_WAIT);
        return poolConfig;
    }

    private static RedisURI constructRedisUri(ConnectionParams connectionParams) {
        Options options = connectionParams.options();

        RedisURI.Builder builder = RedisURI.builder()
                .withHost(connectionParams.host())
                .withPort(connectionParams.port());

        int database = options.database();
        if (database >= 0) {
            builder.withDatabase(database);
        }

        int connectionTimeout = options.connectionTimeout();
        if (connectionTimeout != -1) {
            builder.withTimeout(Duration.ofSeconds(connectionTimeout));
        }

        String clientName = options.clientName();
        if (clientName != null && !clientName.isBlank()) {
            builder.withClientName(clientName);
        }

        String username = connectionParams.username();
        String password = connectionParams.password();
        if (username != null && !username.isBlank()) {
            builder.withAuthentication(username, password);
        } else if (password != null && !password.isBlank()) {
            builder.withPassword(password);
        }

        return builder.build();
    }

    public void releaseResources(Object redisCommands) {
        if (!isPoolingEnabled() || Objects.isNull(redisCommands)) {
            return;
        }

        if (isClusterConnection) {
            objectPool.returnObject(((RedisAdvancedClusterCommands<K, V>) redisCommands).getStatefulConnection());
        } else {
            objectPool.returnObject(((RedisCommands<K, V>) redisCommands).getStatefulConnection());
        }
    }

    private StatefulConnection<K, V> getStatefulRedisConnectionFromPool() throws RedisConnectorException {
        try {
            return objectPool.borrowObject();
        } catch (Exception e) {
            throw new RedisConnectorException("Error occurred while borrowing connection from the pool: %s"
                    .formatted(e.getMessage()), e);
        }
    }

    private RedisClient initializeClient(ConnectionConfig connectionConfig, RedisURI redisURI) {
        SecureSocket secureSocket = connectionConfig.secureSocket();
        KeepAliveConfig keepAlive = resolveKeepAlive(connectionConfig);
        RedisClient redisClient = RedisClient.create(redisURI);

        ClientOptions.Builder clientOptionsBuilder = ClientOptions.builder()
                .timeoutOptions(TimeoutOptions.enabled());
        if (keepAlive != null) {
            clientOptionsBuilder.socketOptions(buildSocketOptions(keepAlive));
        }

        if (secureSocket != null) {
            redisURI.setSsl(true);
            redisURI.setVerifyPeer(secureSocket.verifyMode());
            redisURI.setStartTls(secureSocket.startTls());
            clientOptionsBuilder.sslOptions(constructSslOptions(secureSocket));
        }

        redisClient.setOptions(clientOptionsBuilder.build());
        return redisClient;
    }

    private RedisClusterClient initializeClusterClient(ConnectionConfig connectionConfig, RedisURI redisURI) {
        SecureSocket secureSocket = connectionConfig.secureSocket();
        KeepAliveConfig keepAlive = resolveKeepAlive(connectionConfig);
        RedisClusterClient redisClient = RedisClusterClient.create(redisURI);

        ClusterClientOptions.Builder clientOptionsBuilder = ClusterClientOptions.builder()
                .timeoutOptions(TimeoutOptions.enabled());
        if (keepAlive != null) {
            clientOptionsBuilder.socketOptions(buildSocketOptions(keepAlive));
        }

        if (secureSocket != null) {
            redisURI.setSsl(true);
            redisURI.setVerifyPeer(secureSocket.verifyMode());
            redisURI.setStartTls(secureSocket.startTls());
            clientOptionsBuilder.sslOptions(constructSslOptions(secureSocket));
        }

        redisClient.setOptions(clientOptionsBuilder.build());
        return redisClient;
    }

    private SocketOptions buildSocketOptions(KeepAliveConfig keepAlive) {
        return SocketOptions.builder()
                .keepAlive(SocketOptions.KeepAliveOptions.builder()
                        .idle(Duration.ofSeconds(keepAlive.idle()))
                        .interval(Duration.ofSeconds(keepAlive.interval()))
                        .count(keepAlive.count())
                        .enable()
                        .build())
                .build();
    }

    private KeepAliveConfig resolveKeepAlive(ConnectionConfig connectionConfig) {
        if (connectionConfig instanceof ConnectionParams connectionParams) {
            return connectionParams.options().keepAlive();
        }
        return null;
    }

    private SslOptions constructSslOptions(SecureSocket secureSocket) {

        SslOptions.Builder sslOptionsBuilder = SslOptions.builder();

        TrustStore trustStore = secureSocket.trustStoreCert();
        if (trustStore != null) {
            sslOptionsBuilder.truststore(new File(trustStore.trustStorePath()), trustStore.trustStorePassword());
        }

        String certPath = secureSocket.certPath();
        if (certPath != null) {
            sslOptionsBuilder.trustManager(new File(certPath));
        }

        KeyStore keyStore = secureSocket.keyStore();
        if (keyStore != null) {
            sslOptionsBuilder.keystore(new File(keyStore.keyStorePath()), keyStore.keyStorePassword().toCharArray());
        }

        CertKey certKey = secureSocket.CertKey();
        if (certKey != null) {
            sslOptionsBuilder.keyManager(new File(certKey.certFile()), new File(certKey.keyFile()),
                    certKey.keyPassword() != null ? certKey.keyPassword().toCharArray() : null);
        }

        String[] protocols = secureSocket.protocols();
        if (protocols != null) {
            sslOptionsBuilder.protocols(protocols);
        }

        String[] ciphers = secureSocket.ciphers();
        if (ciphers != null) {
            sslOptionsBuilder.cipherSuites(ciphers);
        }

        return sslOptionsBuilder.build();
    }

    /**
     * Test the pooled connection by borrowing and returning a connection. This is to foresee any connection issues,
     * when pooling is enabled.
     *
     * @throws RedisConnectorException if an error occurs while borrowing or returning a connection
     */
    private void testConnectionPool() throws RedisConnectorException {
        StatefulConnection<K, V> connection = null;
        try {
            connection = objectPool.borrowObject();
            if (connection == null) {
                throw new RedisConnectorException("Failed to borrow a connection from the pool");
            }
        } catch (Exception e) {
            throw new RedisConnectorException(e.getMessage(), e);
        } finally {
            if (Objects.nonNull(connection)) {
                objectPool.returnObject(connection);
            }
        }
    }
}
