# Change Log
This file contains all the notable changes done to the Ballerina Redis package through the releases.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Added Redis Streams support to the `redis:Client`: `xAdd`, `xLen`, `xRange`, `xDel`, `xRead`, `xReadGroup`, `xAck`, `xAutoClaim`, `xGroupCreate`, and `xGroupDestroy`
- Added a `redis:Listener` that reads Redis streams as a consumer of a group, and a `redis:Caller` to acknowledge the entries
- Added distributed tracing for Redis streams: the trace context is propagated in the entries, handler spans continue or link to the producers, and acknowledgements link to the spans that received the entries. The trace context is stored as the `traceparent` and `tracestate` fields of an entry, and is returned in `StreamEntry.traceContext` instead of `StreamEntry.fields`
- Added the `event_*` metrics for Redis streams, and the `module`, `protocol`, `type`, `destination.template`, and `host` tags on the metrics and spans of all the client operations
- Added the `server.address`, `server.port`, and `db.namespace` (database index) tags to the spans of all the client operations

### Changed

- Update the Ballerina distribution to 2201.14.2, which span links need

## [3.5.1] - 2026-11-12

### Changed

- Upgrade Guava to 33.8.0-jre to address CVE-2026-102554

### Fixed

- [Fixed pooled clients busy-spinning and freezing the application on concurrent first use when commons-pool2 2.12+ is on the classpath](https://github.com/ballerina-platform/ballerina-library/issues/9498)

## [3.5.0] - 2026-10-21

### Changed

- [Migrate to Netty 4.2.18.Final and upgrade Lettuce to 7.7.0.RELEASE ahead of the Netty 4.1 end-of-life](https://github.com/ballerina-platform/ballerina-library/issues/9152)
- Migrate to Ballerina SwanLake Update 14 with Java 25 support

## [3.4.0] - 2026-07-24

### Added
- [Added `mGetOptional`, a nil-safe variant of `mGet` that represents a missing key as `()`](https://github.com/ballerina-platform/ballerina-library/issues/8889)
- [Added a `setNxEx` remote function to the `redis:Client` to atomically set a key's value and expiration only if the key does not already exist (`SET key value NX EX ttl`)](https://github.com/ballerina-platform/ballerina-library/issues/8907)

### Changed

### Fixed
- [Fixed `mGet` returning fewer results than requested when the key list contained duplicates](https://github.com/ballerina-platform/ballerina-library/issues/8908)
- [Fixed `mGet` failing with a raw `InherentTypeViolation` error when a key does not exist; it now fails with a clear message pointing to `mGetOptional`](https://github.com/ballerina-platform/ballerina-library/issues/8889)
- [Update Netty version to 4.1.136.Final to fix security vulnerabilities](https://github.com/ballerina-platform/ballerina-library/issues/8924)

## [3.3.0] - 2026-07-06

### Added
- [Added `flushDb` and `flushAll` remote functions to the `redis:Client` to remove all the keys from the currently selected database or from all the databases respectively](https://github.com/ballerina-platform/ballerina-library/issues/8880)

### Changed

### Fixed
- [Fixed client initialization for empty connection configs](https://github.com/ballerina-platform/ballerina-library/issues/6157)

## [3.0.0] - 2024-03-08

### Added
- [Added support for Redis 7.x.x server versions](https://github.com/ballerina-platform/ballerina-library/issues/5953)
- [Added support for Redis cluster connections and cluster-specific operations](https://github.com/ballerina-platform/ballerina-library/issues/4980)
- [Added support for secure connections to Redis servers using SSL/TLS](https://github.com/ballerina-platform/ballerina-library/issues/6053)
- [Added support to directly provide Redis server URI for connection](https://github.com/ballerina-platform/ballerina-library/issues/6053)

### Changed
- [Improved exception handling to return redis module-specific error types, instead of Ballerina generic error values](https://github.com/ballerina-platform/module-ballerinax-redis/pull/197)
