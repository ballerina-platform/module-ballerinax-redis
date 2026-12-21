// Copyright (c) 2020 WSO2 Inc. (http://www.wso2.org) All Rights Reserved.
//
// WSO2 Inc. licenses this file to you under the Apache License,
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

# Ballerina Redis connector provides the capability to access Redis cache.
# This connector lets you to perform operations to access and manipulate key-value data stored in a Redis database. 
# 
@display {label: "Redis Client", iconPath: "icon.png"}
public isolated client class Client {

    # Initialize the Redis client. 
    #
    # + config - configuration for the connector
    # + return - `redis:Error` in case of failures or `nil` if successful. 
    public isolated function init(*ConnectionConfig config) returns Error? {
        check self.initClient(self, config);
    }

    # Initialize redis client.
    #
    # + redisClient - client
    # + clientEndpointConfig - Client end point configuration
    # + return - `redis:Error` if error occurs
    isolated function initClient(Client redisClient, ConnectionConfig clientEndpointConfig) returns Error? = @java:Method {
        'class: "io.ballerina.lib.redis.utils.RedisUtils"
    } external;

    // String operations

    # Append a value to a key.
    #
    # + key - Key referring to a value
    # + value - String value to be appended
    # + return - Length of the string after the operation
    @display {label: "Enrich Value"}
    isolated remote function append(@display {label: "Key"} string key, 
                                    @display {label: "Value To Append"} string value)
                            returns @display {label: "Result String Length"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Count set bits in a string.
    #
    # + key - Key referring to a value
    # + return - Number of bits of the value
    @display {label: "Get Bits of String"}
    isolated remote function bitCount(@display {label: "Key"} string key)
                              returns @display {label: "Bits of String"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Perform bitwise AND between strings.
    #
    # + destination - Result key of the operation
    # + keys - Input keys to perform AND between
    # + return - Size of the string stored in the destination key, that is equal to the size of the longest input
    # string
    @display {label: "Perform Bitwise AND"}
    isolated remote function bitOpAnd(@display {label: "Result Key"} string destination,
                                      @display {label: "Key Array To Perform AND"} string[] keys)
                              returns @display {label: "Size of String"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Perform bitwise OR between strings.
    #
    # + destination - Result key of the operation
    # + keys - Input keys to perform OR between
    # + return - Size of the string stored in the destination key, that is equal to the size of the longest input
    #            string or `redis:Error` if an error occurs
    @display {label: "Perform Bitwise OR"}
    isolated remote function bitOpOr(@display {label: "Result Key"} string destination,
                                     @display {label: "Key Array to Perform OR"} string[] keys)
                             returns @display {label: "Size of String"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Perform bitwise NOT on a string.
    #
    # + destination - Result key of the operation
    # + key - Input key to perform NOT
    # + return - Size of the string stored in the destination key or `redis:Error` if an error occurs
    @display {label: "Perform Bitwise NOT"}
    isolated remote function bitOpNot(@display {label: "Result Key"} string destination,
                                      @display {label: "Key to Perform NOT"} string key)
                              returns @display {label: "Size of String"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Perform bitwise XOR between strings.
    #
    # + destination - Result key of the operation
    # + keys - Input keys to perform XOR between
    # + return - Size of the string stored in the destination key, that is equal to the size of the longest input
    #            string or `redis:Error` if an error occurs
    @display {label: "Perform Bitwise XOR"}
    isolated remote function bitOpXor(@display {label: "Result Key"} string destination,
                                      @display {label: "Key Array To Perform XOR"} string[] keys)
                              returns @display {label: "Size of String"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Decrement integer value of a key by one.
    #
    # + key - Key referring to a value
    # + return - Value of key after the decrement
    @display {label: "Decrement(By One)"}
    isolated remote function decr(@display {label: "Key"} string key) 
                          returns @display {label: "Value"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Decrement integer value of a key by the given number.
    #
    # + key - Key referring to a value
    # + value - Value to be decremented
    # + return - Value of key after decrement or `redis:Error` if an error occurs
    @display {label: "Decrement (By Number)"}
    isolated remote function decrBy(@display {label: "Key"} string key, 
                                    @display {label: "Value To Decrement"} int value)
                            returns @display {label: "Value"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Returns bit value at offset in the string value stored at key.
    #
    # + key - Key referring to a value
    # + offset - Offset in string value
    # + return - Bit value stored at offset or `redis:Error` if an error occurs
    @display {label: "Get Bit At Offset"}
    isolated remote function getBit(@display {label: "Key"} string key, 
                                    @display {label: "Offset"} int offset)
                            returns @display {label: "Bit Value"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Get substring of string stored at a key.
    #
    # + key - Key referring to a value
    # + startPos - Starting point of substring
    # + end - End point of substring
    # + return - Substring or `redis:Error` if an error occurs
    @display {label: "Get Substring"}
    isolated remote function getRange(@display {label: "Key"} string key,
                                      @display {label: "Start Position"} int startPos,
                                      @display {label: "End Position"} int end)
                              returns @display {label: "Substring"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Set string value of key and return its existing value.
    #
    # + key - Key referring to a value
    # + value - Value to be set
    # + return - Existing value stored at key, or nil when key does not exist or `redis:Error` if an error occurs
    @display {label: "Get And Set Value"}
    isolated remote function getSet(@display {label: "Key"} string key, 
                                    @display {label: "New Value"} string value)
                            returns @display {label: "Old Value"} string|Error? = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Get value of key.
    #
    # + key - Key referring to a value
    # + return - Value of key, or nil when key does not exist or `redis:Error` if an error occurs
    @display {label: "Get Value"}
    isolated remote function get(@display {label: "Key"} string key) 
                         returns @display {label: "Value"} string|Error? = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Increment integer value of a key by one.
    #
    # + key - Key referring to a value
    # + return - Value of key after increment
    @display {label: "Increment (By One)"}
    isolated remote function incr(@display {label: "Key"} string key) 
                          returns @display {label: "Result Value"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Increment integer value of key by the given amount.
    #
    # + key - Key referring to a value
    # + value - Amount to increment
    # + return - Value of key after increment
    @display {label: "Increment (By Number)"}
    isolated remote function incrBy(@display {label: "Key"} string key, 
                                    @display {label: "Increment Value"} int value)
                            returns @display {label: "Result Value"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Increment integer value of key by the given float.
    #
    # + key - Key referring to a value
    # + value - Amount to increment
    # + return - Value of key after increment
    @display {label: "Increment (By Float)"}
    isolated remote function incrByFloat(@display {label: "Key"} string key,
                                         @display {label: "Increment Value"} float value)
                                 returns @display {label: "Float Result Value"} float|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Get values of all given keys. Fails with an `Error` if any of the given keys does not
    # exist, since the returned type cannot represent a missing value. Use `mGetOptional` instead
    # if any of the given keys might not exist.
    #
    # + keys - Keys of which values need to be retrieved
    # + return - Array of values at specified keys
    @display {label: "Get Values"}
    isolated remote function mGet(@display {label: "Keys"} string[] keys)
                          returns @display {label: "Values"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Get values of all given keys. Unlike `mGet`, a key that does not exist is represented as
    # `()` in the returned array.
    #
    # + keys - Keys of which values need to be retrieved
    # + return - Array of values at specified keys, with `()` for a missing key
    @display {label: "Get Values (Optional)"}
    isolated remote function mGetOptional(@display {label: "Keys"} string[] keys)
                          returns @display {label: "Values"} string?[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Set multiple keys to multiple values.
    #
    # + keyValueMap - Map of key-value pairs to be set
    # + return - String with value `OK` if the operation was successful
    @display {label: "Set Values"}
    isolated remote function mSet(@display {label: "Key-Value Pair Map"} map<any> keyValueMap)
                          returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Set multiple keys to multiple values, only if none of the keys exist.
    #
    # + keyValueMap - Map of key-value pairs to be set
    # + return - True if the operation was successful, false if it failed
    @display {label: "Set Values If Absent"}
    isolated remote function mSetNx(@display {label: "Map of Key Value Pairs"} map<any> keyValueMap)
                            returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Set value and expiration in milliseconds of a key.
    #
    # + key - Key referring to a value
    # + value - Value to be set
    # + expirationTime - Expiration time in milli seconds
    # + return - `OK` if successful or `redis:Error` if an error occurs
    @display {label: "Set Expirable Value (ms)"}
    isolated remote function pSetEx(@display {label: "Key"} string key, 
                                    @display {label: "Value"} string value,
                                    @display {label: "TTL (ms)"} int expirationTime)
                            returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Set the value of a key.
    #
    # + key - Key referring to a value
    # + value - Values
    # + return - `OK` if successful
    @display {label: "Set Value"}
    isolated remote function set(@display {label: "Key"} string key, 
                                 @display {label: "Value"} string value)
                         returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Sets or clears the bit at offset in the string value stored at key.
    #
    # + key - Key referring to a value
    # + value - Value to be set
    # + offset - Offset at which the value should be set
    # + return - Original bit value stored at offset or `redis:Error` if an error occurs
    @display {label: "Set Bit From Offset"}
    isolated remote function setBit(@display {label: "Key"} string key, 
                                    @display {label: "Value"} int value,
                                    @display {label: "Offset"} int offset)
                            returns @display {label: "Old Bit At Offset"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Set the value and expiration of a key.
    #
    # + key - Key referring to a value
    # + value - Value to be set
    # + expirationTime - Expiration time to be set, in seconds
    # + return - On success `OK` or `redis:Error` if an error occurs
    @display {label: "Set Expirable Value (s)"}
    isolated remote function setEx(@display {label: "Key"} string key, 
                                   @display {label: "Value"} string value,
                                   @display {label: "TTL (s)"} int expirationTime)
                           returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Set value of a key, only if key does not exist.
    #
    # + key - Key referring to a value
    # + value - Value to be set
    # + return - `True` if exist `False` if not or `redis:Error` if an error occurs
    @display {label: "Set Value If Absent"}
    isolated remote function setNx(@display {label: "Key"} string key,
                                   @display {label: "Value"} string value)
                           returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Set the value and expiration of a key, only if the key does not exist. Combines `setNx` and `setEx`
    # into a single atomic operation (`SET key value NX EX expirationTime`).
    #
    # + key - Key referring to a value
    # + value - Value to be set
    # + expirationTime - Expiration time to be set, in seconds
    # + return - `True` if the key was set, `False` if the key already existed, or `redis:Error` if an error occurs
    @display {label: "Set Expirable Value If Absent"}
    isolated remote function setNxEx(@display {label: "Key"} string key,
                                     @display {label: "Value"} string value,
                                     @display {label: "TTL (s)"} int expirationTime)
                             returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Overwrite part of string at key starting at the specified offset.
    #
    # + key - Key referring to a value
    # + offset - Offset at which the value should be set
    # + value - Value to be set
    # + return - Length of the string after it was modified or `redis:Error` if an error occurs
    @display {label: "Overwrite Value From Offset"}
    isolated remote function setRange(@display {label: "Key"} string key,
                                      @display {label: "Start Position"} int offset,
                                      @display {label: "Value"} string value)
                              returns @display {label: "Result String Length"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    # Get length of value stored in a key.
    #
    # + key - Key referring to a value
    # + return - Length of string at key, or 0 when key does not exist or `redis:Error` if an error occurs
    @display {label: "Get String Length"}
    isolated remote function strLen(@display {label: "Key"} string key)
                            returns @display {label: "String Length"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StringCommands"
    } external;

    // list operations

    # Prepend one or multiple values to list.
    #
    # + key - Key referring to a value
    # + values - Values to be prepended
    # + return - Length of list after the push operation(s) or `redis:Error` if an error occurs
    @display {label: "Push Value To List"}
    isolated remote function lPush(@display {label: "Key"} string key, 
                                   @display {label: "Values"} string[] values)
                           returns @display {label: "List Length"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Remove and get the first element in a list.
    #
    # + key - Key referring to a value
    # + return - Value of the first element, or nil when key does not exist or `redis:Error` if an error occurs
    @display {label: "Pop Value From List"}
    isolated remote function lPop(@display {label: "Key"} string key)
                          returns @display {label: "First Element Popped"} string|Error? = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Prepend one or multiple values to a list, only if the list exists.
    #
    # + key - Key referring to a value
    # + values - Values to be prepended
    # + return - Length of the list after the push operation(s)
    @display {label: "Push To Available List"}
    isolated remote function lPushX(@display {label: "Key"} string key, 
                                    @display {label: "Values"} string[] values)
                            returns @display {label: "List Length"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Remove and get the first element in a list, or block until one is available.
    #
    # + timeOut - Timeout in seconds
    # + keys - Keys referring to values
    # + return - `Nil` when no element could be popped and the timeout expired. A map containing one item, with the
    #             key being  the name of the key where an element was popped and the second element  being the value of the
    #             popped element, or `redis:Error` if an error occurs
    @display {label: "Pop List First Element And Block If Absent"}
    isolated remote function bLPop(@display {label: "Timeout (s)"} int timeOut, 
                                   @display {label: "Keys"} string[] keys)
                           returns @display {label: "Key-Value Pair"} map<any>|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Remove and get the last element in a list, or block until one is available.
    #
    # + timeout - Timeout in seconds
    # + keys - Keys referring to values
    # + return - `nil` when no element could be popped and the timeout expired. A map containing one item, with the
    #             key being  the name of the key where an element was popped and the second element being the value of the
    #             popped element, or `redis:Error` if an error occurs
    @display {label: "Pop List Last Element And Block If Absent"}
    isolated remote function bRPop(@display {label: "Timeout (s)"} int timeout, 
                                   @display {label: "Key Referring To a Values"} string[] keys)
                           returns @display {label: "Key-Value Pair"} map<any>|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Get an element from list by its index.
    #
    # + key - Key referring to a value
    # + index - Index from which the element should be retrieved
    # + return - Value at the given index
    @display {label: "Get List Element By Index"}
    isolated remote function lIndex(@display {label: "Key"} string key, 
                                    @display {label: "Index"} int index)
                            returns @display {label: "Value"} string|Error? = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Insert an element before or after another element in a list.
    #
    # + key - Key referring to a value
    # + before - Boolean value representing Whether element should be inserted before or after the pivot
    # + pivot - Pivot position
    # + value - Value to insert
    # + return - Length of the list after the insert operation, or -1 when the value pivot not found, or `redis:Error` if
    #           an error occurs
    @display {label: "Insert To List In Specific Position"}
    isolated remote function lInsert(@display {label: "Key"} string key,
                                     @display {label: "Insert Before or Not"} boolean before,
                                     @display {label: "Place To Insert"} string pivot, @display {label: "Value"} string value)
                             returns @display {label: "Result List Length"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Get length of a list.
    #
    # + key - Key referring to a value
    # + return - Length of list at key or `redis:Error` if an error occurs
    @display {label: "Get List Length"}
    isolated remote function lLen(@display {label: "Key"} string key) 
                          returns @display {label: "List Length"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Get a range of elements from a list.
    #
    # + key - Key referring to a value
    # + startPos - Begining index of the range
    # + stopPos - Last index of the range
    # + return - Array of elements in the specified range or `redis:Error` if an error occurs
    @display {label: "Get Range of List Elements"}
    isolated remote function lRange(@display {label: "Key"} string key, 
                                    @display {label: "Start Position"} int startPos,
                                    @display {label: "End Position"} int stopPos)
                            returns @display {label: "Elements In Range"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Remove elements from list.
    #
    # + key - Key referring to a value
    # + count - Number of elements to be removed
    # + value - Value which the elements to be removed should be equal to
    # + return - Number of elements removed or `redis:Error` if an error occurs
    @display {label: "Remove List Elements"}
    isolated remote function lRem(@display {label: "Key"} string key, 
                                  @display {label: "Member Count"} int count,
                                  @display {label: "Value"} string value)
                          returns @display {label: "Removed Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Set the value of an element in a list by its index.
    #
    # + key - Key of the list
    # + index - Index of the element of which the value needs to be set
    # + value - Value to be set
    # + return - String with the value `OK` if the operation was successful or `redis:Error` if an error occurs
    @display {label: "Set List Element At Index"}
    isolated remote function lSet(@display {label: "Key"} string key, 
                                  @display {label: "Index"} int index,
                                  @display {label: "Value"} string value)
                          returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Trim list to the specified range.
    #
    # + key - Key of the list
    # + startPos - Starting index of the range
    # + stopPos - End index of the range
    # + return - String with the value `OK` if the operation was successful
    @display {label: "Trim List To Range"}
    isolated remote function lTrim(@display {label: "Key"} string key, 
                                   @display {label: "Start Position"} int startPos,
                                   @display {label: "End Position"} int stopPos)
                           returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Remove and get the last element in a list.
    #
    # + key - Key of the list
    # + return - Value of the last element, or `nil` when key does not exist or `redis:Error` if an error occurs
    @display {label: "Pop List Last Element"}
    isolated remote function rPop(@display {label: "Key"} string key)
                          returns @display {label: "Popped Value"} string|Error? = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Remove the last element in a list, append it to another list and return it.
    #
    # + src - Source key
    # + destination - Destination key
    # + return - Element being popped and pushed or `redis:Error` if an error occurs
    @display {label: "Move List Last Element To Another"}
    isolated remote function rPopLPush(@display {label: "Current Key"} string src,
                                       @display {label: "Destination Key"} string destination)
                               returns @display {label: "Value"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Append one or multiple values to a list.
    #
    # + key - Key of the list
    # + values - Array of values to be appended
    # + return - Length of the list after the push operation or `redis:Error` if an error occurs
    @display {label: "Enrich Values To List"}
    isolated remote function rPush(@display {label: "Key"} string key,
                                   @display {label: "Values"} string[] values)
                           returns @display {label: "List Length"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    # Append one or multiple values to a list, only if the list exists.
    #
    # + key - Key of the list
    # + values - Array of values to be appended
    # + return - Length of the list after the push operation or `redis:Error` if an error occurs
    @display {label: "Enrich Values To List If Exists"}
    isolated remote function rPushX(@display {label: "Key"} string key, 
                                    @display {label: "Values"} string[] values)
                            returns @display {label: "List Length"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ListCommands"
    } external;

    // Set Commands

    # Add one or more members to a set.
    #
    # + key - Key of the set
    # + values - Array of values to be added
    # + return - Number of elements that were added to the set, not including all the elements which were
    #            already present in the set, or `redis:Error` if an error occurs
    @display {label: "Add Members To Set"}
    isolated remote function sAdd(@display {label: "Key"} string key, 
                                  @display {label: "Values"} string[] values)
                          returns @display {label: "Number of Elements Added"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Get the number of members in a set
    #
    # + key - Key of the set
    # + return - Cardinality (number of elements) of the set or `redis:Error` if an error occurs
    @display {label: "Get Member Count In Set"}
    isolated remote function sCard(@display {label: "Key"} string key)
                           returns @display {label: "Elements In Set"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Return set resulting from the difference between the first set and all the successive sets
    #
    # + keys - The keys of the sets
    # + return - An array of members of the resulting set or `redis:Error` if an error occurs
    @display {label: "Get Difference of Set"}
    isolated remote function sDiff(@display {label: "Keys"} string[] keys)
                           returns @display {label: "Members"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Obtain the set resulting from the difference between the first set and all the successive.
    # sets and store at the provided destination.
    #
    # + destination - Destination key of the resulting set
    # + keys - Keys of the sets to find the difference of
    # + return - Number of members in the resulting set or `redis:Error` if an error occurs
    @display {label: "Set Difference of Set"}
    isolated remote function sDiffStore(@display {label: "Destination Key"} string destination,
                                        @display {label: "Keys"} string[] keys)
                                returns @display {label: "Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Return the intersection of the provided sets.
    #
    # + keys - Keys of the sets to be intersected
    # + return - Array of members of the resulting set or `redis:Error` if an error occurs
    @display {label: "Get Intersections of Sets"}
    isolated remote function sInter(@display {label: "Keys"} string[] keys)
                            returns @display {label: "Members"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Obtain the intersection of the provided sets and store at the provided destination.
    #
    # + destination - Destination key of the resulting set
    # + keys - Keys of the sets to be intersected
    # + return - Number of members of the resulting set or `redis:Error` if an error occurs
    @display {label: "Set Intersections of Sets"}
    isolated remote function sInterStore(@display {label: "Destination Key"} string destination,
                                         @display {label: "Keys"} string[] keys)
                                 returns @display {label: "Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Determine if a given value is a member of a set.
    #
    # + key - Key of the set
    # + value - Value of a key
    # + return - boolean true/false depending on whether the value is a member of the set or not, or `redis:Error` if an error
    #            occurs
    @display {label: "Check Value In Set"}
    isolated remote function sIsMember(@display {label: "Key"} string key, @display {label: "Value"} string value)
                               returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Get all members in a set.
    #
    # + key - Key of the set
    # + return - Array of all members in the set or `redis:Error` if an error occurs
    @display {label: "Get Members In Set"}
    isolated remote function sMembers(@display {label: "Key"} string key)
                              returns @display {label: "Members"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Move a member from one set to another.
    #
    # + src - Source key
    # + destination - Destination key
    # + member - Member to be moved
    # + return - `True` if the element is moved. `false` if the element is not a member of source and no
    #             operation was performed or `redis:Error` if an error occurs
    @display {label: "Move Member Between Sets"}
    isolated remote function sMove(@display {label: "Source Key"} string src,
                                   @display {label: "Destination Key"} string destination,
                                   @display {label: "Member"} string member)
                           returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Remove and return a random member from a set.
    #
    # + key - Source key
    # + count - Number of members to pop
    # + return - Array of removed elements or `nil` if key does not exist or `redis:Error` if an error occurs
    @display {label: "Pop Set Random Member"}
    isolated remote function sPop(@display {label: "Key"} string key, 
                                  @display {label: "Member Count"} int count)
                          returns @display {label: "Removed Elements"} string[]|Error? = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Get one or multiple random members from a set.
    #
    # + key - Key of the set
    # + count - Number of members to obtain
    # + return - Array of the randomly selected elements, or `nil` when key does not exist or `redis:Error` if an error occurs
    @display {label: "Get Random Members In Set"}
    isolated remote function sRandMember(@display {label: "Key"} string key, 
                                         @display {label: "Member Count"} int count)
                                 returns @display {label: "Elements"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Remove one or more members from a set.
    #
    # + key - Key of the set
    # + members - Array of members to remove
    # + return - Number of members that were removed from the set, not including non existing members or `redis:Error` if
    #            an error occurs
    @display {label: "Remove Members In Set"}
    isolated remote function sRem(@display {label: "Key"} string key, 
                                  @display {label: "Members"} string[] members)
                          returns @display {label: "Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Return the union of multiple sets.
    #
    # + keys - Array of keys of sets
    # + return - Array of members of the resulting set or `redis:Error` if an error occurs
    @display {label: "Get Multiple Sets Union"}
    isolated remote function sUnion(@display {label: "Keys"} string[] keys)
                            returns @display {label: "Members"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    # Return the union of multiple sets.
    #
    # + destination - Destination key of the resulting set
    # + keys - Array of keys of sets
    # + return - Number of members of the resulting set or `redis:Error` if an error occurs
    @display {label: "Set Multiple Sets Union"}
    isolated remote function sUnionStore(@display {label: "Destination Key"} string destination,
                                         @display {label: "Keys"} string[] keys)
                                 returns @display {label: "Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SetCommands"
    } external;

    // Sorted set Commands

    # Add one or more members to a sorted set, or update its score if it already exist.
    #
    # + key - Key of the sorted set
    # + memberScoreMap - Map of members and corresponding scores
    # + return - Number of elements that were added to the sorted set, not including all the elements which were
    #            already present in the set for which the score was updated, or `redis:Error` if an error occurs
    @display {label: "Set Sorted Set Members"}
    isolated remote function zAdd(@display {label: "Key"} string key,
                                  @display {label: "Member-Value Pairs"} map<any> memberScoreMap)
                          returns @display {label: "Added Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Get the number of members in a sorted set.
    #
    # + key - Key of the sorted set
    # + return - Cardinality (number of elements) of the sorted set or `redis:Error` if an error occurs
    @display {label: "Get Sorted Set Member Count"}
    isolated remote function zCard(@display {label: "Key"} string key)
                           returns @display {label: "Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Count the members in a sorted set with scores within the given range.
    #
    # + key - Key of the sorted set
    # + min - Minimum score of the range
    # + max - Maximum score of the range
    # + return - Number of elements in the specified score range or `redis:Error` if an error occurs
    @display {label: "Get Sorted Set Member Count (By Range)"}
    isolated remote function zCount(@display {label: "Key"} string key, @display {label: "Minimum Value"} float min,
                                    @display {label: "Maximum Value"} float max)
                            returns @display {label: "Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Increment the score of a member in a sorted set.
    #
    # + key - Key of the sorted set
    # + amount - Amount to increment
    # + member - Member whose score to be incremented
    # + return - New score of the member or `redis:Error` if an error occurs
    @display {label: "Increment Sorted Set Member"}
    isolated remote function zIncrBy(@display {label: "Key"} string key, @display {label: "Value"} float amount,
                                     @display {label: "Member"} string member)
                             returns @display {label: "Incremented Member Score"} float|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Intersect multiple sorted sets and store the resulting sorted set in a new key.
    #
    # + destination - Destination key of the resulting sorted set
    # + keys - Keys of the sorted sets to be intersected
    # + return - Number of elements in the resulting sorted set or `redis:Error` if an error occurs
    @display {label: "Get Member Count (Sorted Sets Intersection)"}
    isolated remote function zInterStore(@display {label: "Destination Key"} string destination,
                                         @display {label: "Keys"} string[] keys)
                                 returns @display {label: "Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Count the members in a sorted set within the given lexicographical range.
    #
    # + key - Key of the sorted set
    # + min - Minimum lexicographical value of the range
    # + max - Maximum lexicographical value of the range
    # + return - Number of elements in the specified lexicographical value range or `redis:Error` if an error occurs
    @display {label: "Get Member Count (Lexicographical Range)"}
    isolated remote function zLexCount(@display {label: "Key"} string key, @display {label: "Minimum Value"} string min,
                                       @display {label: "Maximum Value"} string max)
                               returns @display {label: "Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Return a range of members in a sorted set, by index.
    #
    # + key - Key of the sorted set
    # + min - Minimum index of the range
    # + max - Maximum index of the range
    # + return - Range of members in a sorted set, by index, or `redis:Error` if an error occurs
    @display {label: "Get Sorted Set Members (By Index Range)"}
    isolated remote function zRange(@display {label: "Key"} string key, 
                                    @display {label: "Minimum Index"} int min,
                                    @display {label: "Maximum Index"} int max)
                            returns @display {label: "Members"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Return a range of members in a sorted set, by lexicographical range from lowest to highest.
    #
    # + key - Key of the sorted set
    # + min - Minimum lexicographical value of the range
    # + max - Maximum lexicographical value of the range
    # + return - Array of members in the specified lexicographical value range ordered from lowest to highest or `redis:Error`
    #            if an error occurs
    @display {label: "Get Sorted Set Members From Lowest (By Lexicographical Range)"}
    isolated remote function zRangeByLex(@display {label: "Key"} string key, 
                                         @display {label: "Minimum Value"} string min,
                                         @display {label: "Maximum Value"} string max)
                                 returns @display {label: "Members"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Return a range of members in a sorted set, by lexicographical range ordered from highest to
    # lowest.
    #
    # + key - Key of the sorted set
    # + min - Lexicographical value of the range
    # + max - Maximum lexicographical value of the range
    # + return - Array of members in the specified lexicographical value range ordered from highest to lowest or `redis:Error`
    #            if an error occurs
    @display {label: "Get Sorted Set Members From Highest (By Lexicographical Range)"}
    isolated remote function zRevRangeByLex(@display {label: "Key"} string key,
                                            @display {label: "Minimum Value"} string min,
                                            @display {label: "Maximum Value"} string max)
                                    returns @display {label: "Members"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Return a range of members in a sorted set, by score from lowest to highest.
    #
    # + key - Key of sorted set
    # + min - Minimum score of range
    # + max - Maximum score of range
    # + return - Array of members in the specified score range ordered from lowest to highest or `redis:Error` if an error
    #            occurs
    @display {label: "Get Sorted Set Members (By Score Range)"}
    isolated remote function zRangeByScore(@display {label: "Key"} string key, 
                                           @display {label: "Minimum Value"} float min,
                                           @display {label: "Maximum Value"} float max)
                                   returns @display {label: "Members"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Determine index of a member in a sorted set.
    #
    # + key - Key of the sorted set
    # + member - Member of which the index needs to be obtained
    # + return - Index of the member or `redis:Error` if an error occurs
    @display {label: "Get Sorted Set Member Index"}
    isolated remote function zRank(@display {label: "Key"} string key, 
                                   @display {label: "Member"} string member)
                           returns @display {label: "Index"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Remove one or more members from a sorted set
    #
    # + key - Key of the sorted set
    # + members - Members to be removed
    # + return - Number of members removed from the sorted set, not including non existing members or `redis:Error` if an
    #            error occurs
    @display {label: "Remove Sorted Set Members"}
    isolated remote function zRem(@display {label: "Key"} string key, 
                                  @display {label: "Members"} string[] members)
                          returns @display {label: "Removed Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Remove all members in a sorted set between the given lexicographical range.
    #
    # + key - Key of the sorted set
    # + min - Minimum lexicographical value of the range
    # + max - Maximum lexicographical value of the range
    # + return - Number of members removed from the sorted set or `redis:Error` if an error occurs
    @display {label: "Deleted Member Count Between Lexicographical Range"}
    isolated remote function zRemRangeByLex(@display {label: "Key"} string key, 
                                            @display {label: "Minimum Value"} string min,
                                            @display {label: "Maximum Value"} string max)
                                    returns @display {label: "Removed Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Remove all members in a sorted set within the given indices.
    #
    # + key - Key of the sorted set
    # + min - Minimum index of the range
    # + max - Maximum index of the range
    # + return - Number of members removed from the sorted set or `redis:Error` if an error occurs
    @display {label: "Deleted Member Count Between Indexes"}
    isolated remote function zRemRangeByRank(@display {label: "Key"} string key, 
                                             @display {label: "Minimum Index"} int min,
                                             @display {label: "Maximum Index"} int max)
                                     returns @display {label: "Removed Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Remove all members in a sorted set within the given scores.
    #
    # + key - Key of the sorted set
    # + min - Minimum score of the range
    # + max - Maximum score of the range
    # + return - Number of members removed from the sorted set or `redis:Error` if an error occurs
    @display {label: "Deleted Member Count Between Scores"}
    isolated remote function zRemRangeByScore(@display {label: "Key"} string key, 
                                              @display {label: "Minimum Value"} float min,
                                              @display {label: "Maximum Value"} float max)
                                      returns @display {label: "Removed Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Return a range of members in a sorted set, by index, ordered highest to lowest.
    #
    # + key - Key of the sorted set
    # + min - Minimum index of the range
    # + max - Maximum index of the range
    # + return - Number of elements in the specified index range or `redis:Error` if an error occurs
    @display {label: "Get Members (By Index Range)"}
    isolated remote function zRevRange(@display {label: "Key"} string key, 
                                       @display {label: "Minimum Index"} int min,
                                       @display {label: "Maximum Index"} int max)
                               returns @display {label: "Members"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Return a range of members in a sorted set, by score from highest to lowest.
    #
    # + key - Key of the sorted set
    # + min - Minimum score of the range
    # + max - Maximum score of the range
    # + return - Array of members in the specified score range ordered from highest to lowest or `redis:Error` if an error
    #            occurs
    @display {label: "Get Members (By Score Range)"}
    isolated remote function zRevRangeByScore(@display {label: "Key"} string key, 
                                              @display {label: "Minimum Value"} float min,
                                              @display {label: "Maximum Value"} float max)
                                      returns @display {label: "Members"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Determine the index of a member in a sorted set
    #
    # + key - Key of the sorted set
    # + member - Member of which the index needs to be obtained
    # + return - Index of the member or `redis:Error` if an error occurs
    @display {label: "Get Sorted Set Member Index"}
    isolated remote function zRevRank(@display {label: "Key"} string key, @display {label: "Member"} string member)
                              returns @display {label: "Index"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Determine the score of a member in a sorted set
    #
    # + key - Key of the sorted set
    # + member - Member of which the score needs to be obtained
    # + return - Score of the member or `redis:Error` if an error occurs
    @display {label: "Get Sorted Set Member Score"}
    isolated remote function zScore(@display {label: "Key"} string key,
                                    @display {label: "Member"} string member)
                            returns @display {label: "Score"} float|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    # Return the union of multiple sorted sets
    #
    # + destination - Destination key of the resulting set
    # + keys - Array of keys of sorted sets
    # + return - Number of members of the resulting sorted set or `redis:Error` if an error occurs
    @display {label: "Get Sorted Sets Union"}
    isolated remote function zUnionStore(@display {label: "Destination Key"} string destination,
                                         @display {label: "Keys"} string[] keys)
                                 returns @display {label: "Member Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.SortedSetCommands"
    } external;

    // Hash Commands

    # Delete one or more hash fields.
    #
    # + key - Key of the hash
    # + fields - Array of fields to be deleted
    # + return - Number of fields that were removed from the hash, not including specified but non existing fields or
    #            `redis:Error` if an error occurs
    @display {label: "Delete Hash Fields"}
    isolated remote function hDel(@display {label: "Key"} string key, 
                                  @display {label: "Fields"} string[] fields)
                          returns @display {label: "Deleted Fields Count"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Determine if a hash field exists.
    #
    # + key - Key of the hash
    # + field - Array of fields to be deleted
    # + return - Boolean `true` if the hash contains the field. boolean false if the hash does not contain
    #            field or key does not exist or `redis:Error` if an error occurs
    @display {label: "Check Hash Field Availability"}
    isolated remote function hExists(@display {label: "Key"} string key, 
                                     @display {label: "Field"} string 'field)
                              returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Get the value of a hash field.
    #
    # + key - Key of the hash
    # + field - Field in the hash
    # + return - Value of the field or `redis:Error` if an error occurs
    @display {label: "Get Hash Field Value"}
    isolated remote function hGet(@display {label: "Key"} string key, 
                                  @display {label: "Field"} string 'field)
                          returns @display {label: "Value of Field"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Get the all values of a hash.
    #
    # + key - Key of the hash
    # + return - Map of field-value pairs or `redis:Error` if an error occurs
    @display {label: "Get Hash Values"}
    isolated remote function hGetAll(@display {label: "Key"} string key)
                             returns @display {label: "Field-value Pairs"} map<any>|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Increment the integer value of a hash field by the given number.
    #
    # + key - Key of the hash
    # + field - Field in the hash
    # + amount - Amount to increment
    # + return - Value of the field or `redis:Error` if an error occurs
    @display {label: "Increment Hash Field (By Number)"}
    isolated remote function hIncrBy(@display {label: "Key"} string key, 
                                     @display {label: "Field"} string 'field,
                                     @display {label: "Increment Value"} int amount)
                             returns @display {label: "Incremented Value"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Increment the float value of a hash field by the given number.
    #
    # + key - Key of the hash
    # + field - Field in the hash
    # + amount - Amount to increment
    # + return - Value of the field or `redis:Error` if an error occurs
    @display {label: "Increment Hash Field (By Float)"}
    isolated remote function hIncrByFloat(@display {label: "Key"} string key, 
                                          @display {label: "Field"} string 'field,
                                          @display {label: "Value To Increment"} float amount)
                                  returns @display {label: "Incremented Value"} float|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Get all the fields in a hash.
    #
    # + key - Key of the hash
    # + return - Array of hash fields or `redis:Error` if an error occurs
    @display {label: "Get Hash Fields"}
    isolated remote function hKeys(@display {label: "Key"} string key)
                           returns @display {label: "Hash Fields"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Get the number of fields in a hash.
    #
    # + key - Key of the hash
    # + return - Number of fields or `redis:Error` if an error occurs
    @display {label: "Get Hash Fields Count"}
    isolated remote function hLen(@display {label: "Key"} string key)
                          returns @display {label: "Number of Hash Fields"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Get the values of all the given hash fields.
    #
    # + key - Key of the hash
    # + fields - Array of hash fields
    # + return - Map of field-value pairs or `redis:Error` if an error occurs
    @display {label: "Get Hash Fields Values"}
    isolated remote function hMGet(@display {label: "Key"} string key, 
                                   @display {label: "Fields"} string[] fields)
                           returns @display {label: "Field-Value Pairs"} map<any>|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Set multiple hash fields to multiple values.
    #
    # + key - Key of the hash
    # + fieldValueMap - Map of field-value pairs
    # + return - String with the value `OK` if the operation was successful, or `redis:Error` if an error occurs
    @display {label: "Set Hash Fields"}
    isolated remote function hMSet(@display {label: "Key"} string key,
                                   @display {label: "Field-Value Pairs"} map<any> fieldValueMap)
                           returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Set the string value of a hash field.
    #
    # + key - Key of the hash
    # + field - Field in the hash
    # + value - Value to be set to the field
    # + return - Boolean `true` if field is a new field in the hash and value was set. boolean false if
    #            field already exists in the hash and the value was updated, or `redis:Error` if an error occurs
    @display {label: "Set Hash Field"}
    isolated remote function hSet(@display {label: "Key"} string key,
                                  @display {label: "Hash Field"} string 'field,
                                  @display {label: "Value"} string value)
                          returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Set the string value of a hash field, only if the field does not exist.
    #
    # + key - Key of the hash
    # + field - Field in the hash
    # + value - Value to be set to the field
    # + return - Boolean `true` if field is a new field in the hash and value was set. boolean false if
    #            field already exists in the hash and no operation was performed, or `redis:Error` if an error occurs
    @display {label: "Set Hash Field If Absent"}
    isolated remote function hSetNx(@display {label: "Key"} string key, 
                                    @display {label: "Hash Field"} string 'field,
                                    @display {label: "Value"} string value) 
                            returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Get the string length of the field value in a hash.
    #
    # + key - Key of the hash
    # + field - Field in the hash
    # + return - Length of the field value, or 0 when field is not present in the hash or key does
    #            not exist at all, or `redis:Error` if an error occurs
    @display {label: "Get Value String Length"}
    isolated remote function hStrLen(@display {label: "Key"} string key, 
                                     @display {label: "Hash Field"} string 'field)
                             returns @display {label: "String Length"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    # Get all the values in a hash.
    #
    # + key - Key of the hash
    # + return - Array of values in the hash, or an empty array when key does not exist or `redis:Error` if an error occurs
    @display {label: "Get Values In Hash"}
    isolated remote function hVals(@display {label: "Key"} string key)
                           returns @display {label: "Values"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.HashCommands"
    } external;

    // Key Commands

    # Delete one or more keys.
    #
    # + keys - Key to be deleted
    # + return - Number of keys that were removed
    @display {label: "Delete Keys"}
    isolated remote function del(@display {label: "Keys"} string[] keys)
                         returns @display {label: "Number of Keys Deleted"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Determine how many keys exist.
    #
    # + keys - Keys of which existence to be found out
    # + return - Number of existing keys or `redis:Error` if an error occurs
    @display {label: "Check Keys"}
    isolated remote function exists(@display {label: "Keys"} string[] keys)
                            returns @display {label: "Number of Keys Exists"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Set a key's time to live in seconds.
    #
    # + key - Keys of which expiry time to be set
    # + seconds - Expiry in seconds
    # + return - Boolean `true` if the timeout was set. false if key does not exist or the timeout could not be set or
    # `redis:Error` if an error occurs
    @display {label: "Set TTL (s)"}
    isolated remote function expire(@display {label: "Key"} string key, @display {label: "TTL (s)"} int seconds)
                            returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Find all keys matching the given pattern.
    #
    # + pattern - Pattern to match
    # + return - Array of keys matching the given pattern or `redis:Error` if an error occurs
    @display {label: "Get Matching Keys"}
    isolated remote function keys(@display {label: "Pattern String"} string pattern)
                          returns @display {label: "Keys"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Move a key to another database.
    #
    # + key - Key to be moved
    # + database - Database to which the key needs to be moved
    # + return - Boolean true if key was succesfully moved, boolean false otherwise or `redis:Error` if an error occurs
    @display {label: "Move Key"}
    isolated remote function move(@display {label: "Key"} string key,
                                  @display {label: "Destination Database"} int database)
                          returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Remove the expiration from a key.
    #
    # + key - Key of which expiry time should be removed
    # + return - Boolean `true` if the timeout was removed. boolean `false` if key does not exist or does not have
    #            an associated timeout, or `redis:Error` if an error occurs
    @display {label: "Remove Key Timeout"}
    isolated remote function persist(@display {label: "Key"} string key) 
                             returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Set a key's time to live in milliseconds.
    #
    # + key - Key of which expiry time should be removed
    # + expirationTime - Expiry time in milli seconds
    # + return - Boolean `true` if the timeout was set. boolean false if key does not exist or the timeout could not
    #            be set, or `redis:Error` if an error occurs
    @display {label: "Set TTL (ms)"}
    isolated remote function pExpire(@display {label: "Key"} string key,
                                     @display {label: "TTL (ms)"} int expirationTime)
                             returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Get the time to live for a key in milliseconds.
    #
    # + key - Key of which time-to-live should be obtained
    # + return - TTL of the key, in milli seconds or `redis:Error` if an error occurs
    @display {label: "Get TTL (ms)"}
    isolated remote function pTtl(@display {label: "Key"} string key)
                          returns @display {label: "TTL (ms)"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Return a random key from the keyspace.
    #
    # + return - Random key, or `nil` when the database is empty or `redis:Error` if an error occurs
    @display {label: "Get Random Key"}
    isolated remote function randomKey() returns @display {label: "Key"} string|Error? = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Rename a key.
    #
    # + key - Key to be renamed
    # + newName - New name of the key
    # + return - String with the value `OK` if the operation was successful or `redis:Error` if an error occurs
    @display {label: "Rename Key"}
    isolated remote function rename(@display {label: "Key"} string key, 
                                    @display {label: "New Key Name"} string newName)
                            returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Rename a key, only if the new key does not exist.
    #
    # + key - Key to be renamed
    # + newName - New name of the key
    # + return - Boolean `true` if key was renamed to newkey. boolean `false` if newkey already exists. Or `redis:Error` if an
    # error occurs
    @display {label: "Rename Key If Absent"}
    isolated remote function renameNx(@display {label: "Key"} string key, 
                                      @display {label: "New Key Name"} string newName)
                              returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Sort elements in a list, set or sorted set.
    #
    # + key - Key of the data type to be sorted
    # + return - Sorted array containing the members of the sorted data type or `redis:Error` if an error occurs
    @display {label: "Sort Elements"}
    isolated remote function sort(@display {label: "Key"} string key)
                          returns @display {label: "Sorted Members"} string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Get the time to live for a key.
    #
    # + key - Key of which the time to live needs to be obtained
    # + return - Time to live in seconds or a negative value/`redis:Error` in order to signal an error in evaluating ttl.
    #            Whether it is a negative value of an `redis:Error` would differ depending on whether the error occurs at DB
    #            level or the driver level
    @display {label: "Get Key TTL"}
    isolated remote function ttl(@display {label: "Key"} string key)
                         returns @display {label: "TTL (s)"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    # Determine the type stored at key.
    #
    # + key - Key of which the type needs to be obtained
    # + return - Type stored at key
    @display {label: "Get Key Type"}
    isolated remote function redisType(@display {label: "Key"} string key)
                               returns @display {label: "Type Of Key"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.KeyCommands"
    } external;

    // Stream operations

    # Add an entry to a stream. The stream is created if it does not exist.
    #
    # + key - Key of the stream
    # + fields - Fields of the entry. There must be at least one
    # + options - ID of the entry and how to trim the stream
    # + return - ID of the entry
    @display {label: "Add Stream Entry"}
    isolated remote function xAdd(@display {label: "Key"} string key,
                                  @display {label: "Fields"} map<string> fields,
                                  *StreamAddOptions options)
                                  returns @display {label: "Entry ID"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StreamCommands"
    } external;

    # Retrieve the number of entries in a stream.
    #
    # + key - Key of the stream
    # + return - Number of entries
    @display {label: "Get Stream Length"}
    isolated remote function xLen(@display {label: "Key"} string key)
                                  returns @display {label: "Number of Entries"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StreamCommands"
    } external;

    # Look up the entries of a stream between two IDs, without consuming them.
    #
    # + key - Key of the stream
    # + startId - First ID, or `-` for the first entry of the stream
    # + endId - Last ID, or `+` for the last entry of the stream
    # + count - Maximum number of entries
    # + return - Entries in the order of their IDs
    @display {label: "Get Stream Entries"}
    isolated remote function xRange(@display {label: "Key"} string key,
                                    @display {label: "Start ID"} string startId = "-",
                                    @display {label: "End ID"} string endId = "+",
                                    @display {label: "Count"} int? count = ())
                                    returns @display {label: "Entries"} StreamEntry[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StreamCommands"
    } external;

    # Delete entries from a stream.
    #
    # + key - Key of the stream
    # + ids - IDs of the entries
    # + return - Number of entries deleted
    @display {label: "Delete Stream Entries"}
    isolated remote function xDel(@display {label: "Key"} string key,
                                  @display {label: "Entry IDs"} string[] ids)
                                  returns @display {label: "Number of Entries"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StreamCommands"
    } external;

    # Read entries from streams without a consumer group.
    #
    # + streams - Key of each stream and the ID to read after: `0` for the first entry, or `$` for the entries added
    #             from now on
    # + options - Maximum number of entries, and how long to wait for one
    # + return - Entries of all the streams, or an empty array if there is none
    @display {label: "Read Streams"}
    isolated remote function xRead(@display {label: "Streams"} map<string> streams,
                                   *StreamReadOptions options)
                                   returns @display {label: "Entries"} StreamEntry[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StreamCommands"
    } external;

    # Read entries from streams as a consumer of a group. The entries stay pending until they are acknowledged with
    # `xAck`.
    #
    # + groupName - Name of the consumer group
    # + consumerName - Name of the consumer
    # + streams - Keys of the streams
    # + options - Which entries to read, and how long to wait for one
    # + return - Entries of all the streams, or an empty array if there is none
    @display {label: "Read Streams As Consumer"}
    isolated remote function xReadGroup(@display {label: "Group Name"} string groupName,
                                        @display {label: "Consumer Name"} string consumerName,
                                        @display {label: "Streams"} string[] streams,
                                        *StreamReadGroupOptions options)
                                        returns @display {label: "Entries"} StreamEntry[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StreamCommands"
    } external;

    # Acknowledge entries that a consumer of a group has handled.
    #
    # + key - Key of the stream
    # + groupName - Name of the consumer group
    # + ids - IDs of the entries
    # + return - Number of entries acknowledged, without the ones that were not pending
    @display {label: "Acknowledge Stream Entries"}
    isolated remote function xAck(@display {label: "Key"} string key,
                                  @display {label: "Group Name"} string groupName,
                                  @display {label: "Entry IDs"} string[] ids)
                                  returns @display {label: "Number of Entries"} int|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StreamCommands"
    } external;

    # Take over entries that a consumer of a group has read and not acknowledged for some time.
    #
    # + key - Key of the stream
    # + groupName - Name of the consumer group
    # + consumerName - Name of the consumer that takes the entries over
    # + minIdleTime - Time in seconds since the entries were last delivered
    # + startId - ID to start from. Use the `nextId` of the previous call to continue
    # + count - Maximum number of entries. By default, 100
    # + return - Entries that were taken over, and the ID to continue from
    @display {label: "Claim Stream Entries"}
    isolated remote function xAutoClaim(@display {label: "Key"} string key,
                                        @display {label: "Group Name"} string groupName,
                                        @display {label: "Consumer Name"} string consumerName,
                                        @display {label: "Minimum Idle Time (s)"} decimal minIdleTime,
                                        @display {label: "Start ID"} string startId = "0-0",
                                        @display {label: "Count"} int? count = ())
                                        returns @display {label: "Result"} StreamClaimResult|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StreamCommands"
    } external;

    # Create a consumer group.
    #
    # + key - Key of the stream
    # + groupName - Name of the consumer group
    # + id - ID after which the group starts to read: `$` for only the entries added from now on, or `0` for all of them
    # + makeStream - Whether to create the stream if it does not exist
    # + return - `redis:Error` if an error occurs, for example when the group exists
    @display {label: "Create Consumer Group"}
    isolated remote function xGroupCreate(@display {label: "Key"} string key,
                                          @display {label: "Group Name"} string groupName,
                                          @display {label: "ID"} string id = "$",
                                          @display {label: "Create Stream"} boolean makeStream = true)
                                          returns Error? = @java:Method {
        'class: "io.ballerina.lib.redis.StreamCommands"
    } external;

    # Delete a consumer group and its pending entries.
    #
    # + key - Key of the stream
    # + groupName - Name of the consumer group
    # + return - Whether there was such a group
    @display {label: "Delete Consumer Group"}
    isolated remote function xGroupDestroy(@display {label: "Key"} string key,
                                           @display {label: "Group Name"} string groupName)
                                           returns @display {label: "Result"} boolean|Error = @java:Method {
        'class: "io.ballerina.lib.redis.StreamCommands"
    } external;

    // Cluster Commands

    # Retrieve information and statistics about the cluster observed by the current node.
    # This command is exclusively available in cluster mode. If the connection is in a non-clustered mode,
    # the API will return a `redis:Error`. Other errors will also be appropriately handled.
    #
    # + return - a bulk-string-reply as a string array or, 
    # a `redis:Error` if the connection is non-clustered or encounters any other errors.
    isolated remote function clusterInfo() returns string[]|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ClusterCommands"
    } external;

    // Connection Commands

    # Ping the server.
    #
    # + return - String with the value `PONG` if the operation was successful
    @display {label: "Ping the server"}
    isolated remote function ping() returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ConnectionCommands"
    } external;

    # Authenticate to the server.
    #
    # + password - Password to authenticate
    # + return - String with the value `OK` if the operation was successful or `redis:Error` if an error occurs
    @display {label: "Authenticate Server"}
    isolated remote function auth(@display {label: "Password"} string password)
                          returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ConnectionCommands"
    } external;

    # Echo the given string.
    #
    # + message - Message to be echo-ed
    # + return - Message itself if the operation was successful or `redis:Error` if an error occurs
    @display {label: "Echo Input String"}
    isolated remote function echo(@display {label: "String To Echo"} string message)
                          returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ConnectionCommands"
    } external;

    # Remove all the keys from the currently selected database.
    #
    # + return - String with the value `OK` if the operation was successful or `redis:Error` if an error occurs
    @display {label: "Flush Database"}
    isolated remote function flushDb() returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ConnectionCommands"
    } external;

    # Remove all the keys from all the databases.
    #
    # + return - String with the value `OK` if the operation was successful or `redis:Error` if an error occurs
    @display {label: "Flush All Databases"}
    isolated remote function flushAll() returns @display {label: "Result"} string|Error = @java:Method {
        'class: "io.ballerina.lib.redis.ConnectionCommands"
    } external;

    # Close the connection.
    #
    # + return - `nil` if the operation was successful or an `redis:Error` if an error occurs
    public isolated function close() returns Error? = @java:Method {
        'class: "io.ballerina.lib.redis.ConnectionCommands"
    } external;
}
