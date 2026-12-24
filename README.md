<a href="https://central.sonatype.com/artifact/org.bsc.async/async-generator"><img src="https://img.shields.io/maven-central/v/org.bsc.async/async-generator.svg">
</a>

# java-async-generator

A Java version of Javascript async generator. 
Idea is to create an iterator-like interface that emit elements as [CompletableFuture] ( the Java counterpart of Javascript Promise ) enabling asynchronous iteration over data 


## Releases 

**Note: ‼️**
> From release 6.0.0, the minimum supported Java version is Java 21.
> Releases 3.x through 5.x require Java 17. The `async-generator-jdk8` artifact
> is no longer available from release 3.0.0 onward.


## Installation

**Maven**
```xml
<dependency>
    <groupId>org.bsc.async</groupId>
    <artifactId>async-generator</artifactId>
    <version>6.1.0</version> <!-- Or the current release version -->
</dependency>
```

## Building

Use the included Maven Wrapper, pinned to Maven 3.9.16, with JDK 21:

```bash
./mvnw --version
./mvnw -B clean verify
```

On Windows, use `mvnw.cmd` instead of `./mvnw`. The wrapper downloads Maven
on first use. GitHub workflows also use the wrapper to keep the Maven version consistent.

To publish a signed release with your Central credentials and GPG key configured:

```bash
./mvnw -B -Prelease clean source:jar javadoc:jar deploy
```

Use `./mvnw` for releases to avoid the Maven 3.10 staging metadata incompatibility
with the current Central Publishing Plugin. Include `clean` to remove previous staging files.

## Samples

### Create an Async Generator to make multiple API calls
 
```java

AsyncGenerator<Response> makeMultipleApiCalls(List<RequestData> requestsData) {
    return AsyncGenerator.map(requestsData, requestData -> {

                CompletableFuture<Response> res = asyncApiCall( requestData );

                return res;
    });
    
}

List<RequestData> resquestsData = .... 

// can iterate using lambda function (Consumer)
makeMultipleApiCalls( resquestsData )
        .forEachAsync( response -> logger.info( "Api response: " + response ) )
        .join();

// can iterate using classic for( : )
AsyncGenerator<Response> generator = makeMultipleApiCalls( resquestsData );

for( Response response : generator ) {
    logger.info( "Api response: " + response )
}        

```
## Cancellation

Take a look the new [Cancellation](CANCELLATION.md) feature

## Articles:

* [How to stream data over HTTP using Java Servlet and Fetch API](https://bsorrentino.github.io/bsorrentino/web/2024/07/21/how-to-stream-data-in-java.html)

[CompletableFuture]: https://docs.oracle.com/en/java/javase/11/docs/api/java.base/java/util/concurrent/CompletableFuture.html
