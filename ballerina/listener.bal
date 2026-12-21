// Copyright (c) 2026 WSO2 LLC. (http://www.wso2.org)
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

import ballerina/jballerina.java;

# Reads Redis streams as a consumer of a group, and gives the entries to the attached service.
#
# An entry can be delivered more than once: when the handler fails, or the listener stops before the entry is
# acknowledged, the entry stays pending. It is delivered again when a listener with the same group and consumer name
# starts, or when a listener with `claimMinIdleTime` takes it over.
@display {label: "Redis Listener", iconPath: "icon.png"}
public isolated class Listener {

    # Connects the listener to the Redis server.
    #
    # + config - Configurations of the listener
    # + return - `redis:Error` in case of failures or `nil` if successful
    public isolated function init(*ListenerConfig config) returns Error? {
        ConnectionConfig connectionConfig = {
            connection: config.connection,
            isClusterConnection: config.isClusterConnection
        };
        SecureSocket? secureSocket = config.secureSocket;
        if secureSocket is SecureSocket {
            connectionConfig.secureSocket = secureSocket;
        }
        string|string[] streams = config.streams;
        check self.initListener(connectionConfig, streams is string[] ? streams : [streams], config);
    }

    isolated function initListener(ConnectionConfig connectionConfig, string[] streams, ListenerConfig config)
            returns Error? = @java:Method {
        name: "init",
        'class: "io.ballerina.lib.redis.listener.StreamListener"
    } external;

    # Attaches a service to the listener. A listener can have only one service.
    #
    # + 'service - The service to be attached
    # + name - Not used
    # + return - `redis:Error` in case of failures or `nil` if successful
    public isolated function attach(Service 'service, string[]|string? name = ()) returns Error? {
        return self.attachService('service);
    }

    isolated function attachService(Service 'service) returns Error? = @java:Method {
        name: "attach",
        'class: "io.ballerina.lib.redis.listener.StreamListener"
    } external;

    # Detaches the service from the listener.
    #
    # + 'service - The service to be detached
    # + return - `redis:Error` in case of failures or `nil` if successful
    public isolated function detach(Service 'service) returns Error? = @java:Method {
        'class: "io.ballerina.lib.redis.listener.StreamListener"
    } external;

    # Creates the consumer group on each stream that does not have it, and starts to read the streams.
    #
    # + return - `redis:Error` in case of failures or `nil` if successful
    public isolated function 'start() returns Error? = @java:Method {
        'class: "io.ballerina.lib.redis.listener.StreamListener"
    } external;

    # Stops reading, waits up to 30 seconds for the running handlers, and closes the connections.
    #
    # + return - `redis:Error` in case of failures or `nil` if successful
    public isolated function gracefulStop() returns Error? = @java:Method {
        'class: "io.ballerina.lib.redis.listener.StreamListener"
    } external;

    # Stops reading and closes the connections without waiting for the running handlers.
    #
    # + return - `redis:Error` in case of failures or `nil` if successful
    public isolated function immediateStop() returns Error? = @java:Method {
        'class: "io.ballerina.lib.redis.listener.StreamListener"
    } external;
}

# Acknowledges the stream entries given to a service.
public isolated client class Caller {

    # Acknowledges entries of this call to the service. Entries that are not acknowledged stay pending.
    #
    # + ids - IDs of the entries, or `()` for all the entries of this call
    # + return - Number of entries acknowledged, without the ones that were not pending, or a `redis:Error`
    isolated remote function ack(string[]? ids = ()) returns int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.listener.StreamCaller"
    } external;
}
