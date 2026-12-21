// Copyright (c) 2023 WSO2 LLC. (http://www.wso2.org) 
//
// WSO2 LLC. licenses this file to you under the Apache License,
// Version 2.0 (the "License"); you may not use this file except
// in compliance with the License.
// You may obtain a copy of the License at
//
// http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing,
// software distributed under the License is distributed on an
// "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
// KIND, either express or implied.  See the License for the
// specific language governing permissions and limitations
// under the License.
import ballerina/crypto;

# The client endpoint configuration for Redis.
#
# + connection - Connection configurations of the Redis server. This can be either a single URI or a set of parameters
# + connectionPooling - Flag to indicate whether connection pooling is enabled
# + isClusterConnection - Flag to indicate whether the connection is a cluster connection
# + secureSocket - Configurations related to SSL/TLS encryption
@display {label: "Connection Config"}
public type ConnectionConfig record {|
    @display {label: "Connection Type"}
    ConnectionUri|ConnectionParams connection = "redis://localhost:6379";
    @display {label: "Connection Pooling Enabled"}
    boolean connectionPooling = false;
    @display {label: "Cluster Mode Enabled"}
    boolean isClusterConnection = false;
    @display {label: "Secure Socket Configurations"}
    SecureSocket secureSocket?;
|};

# The connection parameters based configurations.
#
# + host - Host address of the Redis database  
# + port - Port of the Redis database  
# + username - The username for the Redis database
# + password - The password for the Redis database  
# + options - Other connection options of the connection configuration
@display {label: "Connection Parameters"}
public type ConnectionParams record {|
    @display {label: "Host"}
    string host = "localhost";
    @display {label: "Port"}
    int port = 6379;
    @display {label: "Username"}
    string username?;
    @display {label: "Password"}
    string password?;
    @display {label: "Connection Options"}
    Options options = {};
|};

# The redis Connection URI based configurations. This can become useful when working with 
# managed Redis databases, where the cloud provider usually provides a connection URI.
#
# + uri - The connection URI for the Redis database
@display {label: "Connection URI"}
public type ConnectionUri string;

# TCP keep-alive configuration for detecting stale connections.
#
# + idle - Time in seconds the connection must be idle before the first keep-alive probe is sent
# + interval - Time in seconds between individual keep-alive probes
# + count - Maximum number of keep-alive probes before the connection is considered dead
public type KeepAliveConfig record {|
    int idle = 7200;
    int interval = 75;
    int count = 9;
|};

# Connection options for Redis client endpoint.
#
# + clientName - Name of the client
# + database - Database index which the client should interact with. Not applicable for cluster connections
# + connectionTimeout - Connection timeout in seconds
# + keepAlive - TCP keep-alive configuration for detecting stale connections.
#   Set to `()` (nil) to disable. Default is `()` (disabled).
@display {label: "Connection Options"}
public type Options record {|
    @display {label: "Client Name"}
    string clientName?;
    @display {label: "Database Index"}
    int database = 0;
    @display {label: "Connection Timeout"}
    int connectionTimeout = 60;
    @display {label: "Keep Alive Configuration"}
    KeepAliveConfig? keepAlive = ();
|};

# Configurations for secure communication with the Redis server.
#
# + cert - Configurations associated with `crypto:TrustStore` or single certificate file that the client trusts  
# + key - Configurations associated with `crypto:KeyStore` or combination of certificate and private key of the client  
# + protocols - List of protocols used for the connection established to Redis Server, such as TLSv1.2, TLSv1.1, TLSv1.
# + ciphers - List of ciphers to be used for SSL connections
# + verifyMode - The SSL/TLS verification mode. This can be either NONE, CA, or FULL.
# + startTls - Whether StartTLS is enabled
@display {label: "Secure Socket Configurations"}
public type SecureSocket record {|
    @display {label: "Certificate"}
    crypto:TrustStore|string cert?;
    @display {label: "Key"}
    crypto:KeyStore|CertKey key?;
    @display {label: "Protocols to be used for the connection to the Redis Server"}
    string[] protocols?;
    @display {label: "Ciphers"}
    string[] ciphers?;
    @display {label: "Peer Verification Mode"}
    SslVerifyMode verifyMode = FULL;
    @display {label: "StartTLS Enabled"}
    boolean startTls = false;
|};

# Represents a combination of certificate, private key, and private key password if encrypted.
#
# + certFile - File containing the certificate
# + keyFile - File containing the private key in PKCS8 format
# + keyPassword - Password of the private key if it is encrypted
@display {label: "Certificate Key Configurations"}
public type CertKey record {|
    @display {label: "Certificate File Path"}
    string certFile;
    @display {label: "Private Key File Path"}
    string keyFile;
    @display {label: "Private Key Password"}
    string keyPassword?;
|};

# Represents the SSL/TLS verification mode.
#
# + NONE - No verification
# + CA - Verify the server's certificate against the provided CA certificates
# + FULL - Verify the server's certificate against the provided CA certificates and also verify the server's hostname
public enum SslVerifyMode {
    NONE,
    CA,
    FULL
}

# An entry of a Redis stream.
#
# + 'stream - Key of the stream
# + id - ID of the entry
# + fields - Fields of the entry
# + traceContext - W3C trace context of the producer (`traceparent` and `tracestate`), when the entry carries one.
#   The client stores it as extra fields of the entry when tracing is enabled, and it is not part of `fields`.
public type StreamEntry record {|
    string 'stream;
    string id;
    map<string> fields;
    map<string> traceContext?;
|};

# Options of adding an entry to a stream.
#
# + id - ID of the entry. By default, Redis generates one
# + maxLength - Removes the oldest entries until the stream has at most this many. By default, nothing is removed
# + approximateTrimming - Whether Redis may keep slightly more than `maxLength` entries, which is much more efficient
public type StreamAddOptions record {|
    string id = "*";
    int maxLength?;
    boolean approximateTrimming = true;
|};

# Options of reading streams.
#
# + count - Maximum number of entries to read from each stream
# + blockTime - Time in seconds to wait for an entry when there is none. It must be shorter than the connection timeout.
#   By default, the read does not wait. A client without connection pooling runs no other command while it waits.
public type StreamReadOptions record {|
    int count?;
    decimal blockTime?;
|};

# Options of reading streams as a consumer of a group.
#
# + noAck - Whether Redis takes the entries as acknowledged when it delivers them
# + pending - Whether to read again the entries this consumer has read and not acknowledged, in place of new ones
public type StreamReadGroupOptions record {|
    *StreamReadOptions;
    boolean noAck = false;
    boolean pending = false;
|};

# Entries taken over from other consumers of a group.
#
# + nextId - ID to start the next call from, or `0-0` when all the pending entries have been looked at
# + entries - Entries that were taken over
public type StreamClaimResult record {|
    string nextId;
    StreamEntry[] entries;
|};

# Configurations of a listener.
#
# + connection - Connection configurations of the Redis server. This can be either a single URI or a set of parameters
# + isClusterConnection - Flag to indicate whether the connection is a cluster connection
# + secureSocket - Configurations related to SSL/TLS encryption
# + streams - Key or keys of the streams to read
# + groupName - Name of the consumer group. The listener creates the group on the streams that do not have it
# + consumerName - Name of this consumer. It must be unique in the group, and stay the same across restarts for the
#   listener to get back the entries it had not acknowledged
# + groupStartId - ID after which a group created by the listener starts to read: `$` for only the entries added from
#   then on, or `0` for all the entries of the stream
# + batchSize - Maximum number of entries given to the service at a time
# + pollingTimeout - Time in seconds a read waits for new entries. It must be shorter than the connection timeout
# + autoAck - Whether to acknowledge the entries when the service has handled them without an error. When this is
#   `false`, the service acknowledges them with the `redis:Caller`
# + claimMinIdleTime - Takes over the entries of any consumer of the group, this one included, that have been pending for
#   this time in seconds. It must be longer than the service takes to handle and acknowledge an entry. By default,
#   nothing is taken over
@display {label: "Listener Config"}
public type ListenerConfig record {|
    @display {label: "Connection Type"}
    ConnectionUri|ConnectionParams connection = "redis://localhost:6379";
    @display {label: "Cluster Mode Enabled"}
    boolean isClusterConnection = false;
    @display {label: "Secure Socket Configurations"}
    SecureSocket secureSocket?;
    @display {label: "Streams"}
    string|string[] streams;
    @display {label: "Group Name"}
    string groupName;
    @display {label: "Consumer Name"}
    string consumerName;
    @display {label: "Group Start ID"}
    string groupStartId = "$";
    @display {label: "Batch Size"}
    int batchSize = 10;
    @display {label: "Polling Timeout (s)"}
    decimal pollingTimeout = 1;
    @display {label: "Auto Acknowledge"}
    boolean autoAck = true;
    @display {label: "Minimum Idle Time To Claim (s)"}
    decimal claimMinIdleTime?;
|};

# A service that handles the entries of Redis streams.
#
# It must have a remote function named `onStreamEntries`, which takes an array of `StreamEntry` and, optionally, a
# `Caller`. The entries of one call come from one stream. It can also have a remote function named `onError`, which takes
# an `Error` and is called when reading, handling or acknowledging entries fails.
public type Service distinct service object {
};
