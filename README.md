# Chunky

![chunkylogo](https://user-images.githubusercontent.com/17698576/171119146-122497e4-7527-438b-8f8e-c1c04c2841b9.jpg)

Minecraft chunk pre-generator, supporting a wide variety of server implementations including Spigot, Paper, Fabric, Forge, NeoForge, and Sponge.

Pre-generate chunks, quickly, efficiently, and safely!

## Getting Started

- [Installing](https://github.com/pop4959/Chunky/wiki/Installing)
- [Pre-generating Chunks](https://github.com/pop4959/Chunky/wiki/Pregeneration)
- [Command Reference](https://github.com/pop4959/Chunky/wiki/Commands)

## Building and testing

Install JDK 25 and use the included Gradle wrapper. To run the shared tests, use `./gradlew :chunky-common:test` (Windows: `.\gradlew.bat :chunky-common:test`). Run the wrapper with `build` to build all supported versions. Each platform's JAR is placed under its `build/libs` folder.

If a chunk fails to load during pre-generation, Chunky pauses the task and prints the world and chunk coordinates. After resolving the reported problem, use `/chunky continue` to retry from the saved checkpoint.

## Support

For questions about Chunky, first try the [Wiki](https://github.com/pop4959/Chunky/wiki) to see if your question is already answered there.

If you can't find what you're looking for, visit us in the #chunky channel on our [Discord server](https://discord.gg/ZwVJukcNQG).

## Special Thanks

[![yklogo](https://www.yourkit.com/images/yklogo.png)](https://www.yourkit.com/)

YourKit supports open source projects with innovative and intelligent tools for monitoring and profiling Java and .NET applications. YourKit is the creator of [YourKit Java Profiler](https://www.yourkit.com/java/profiler/), [YourKit .NET Profiler](https://www.yourkit.com/.net/profiler/),
and [YourKit YouMonitor](https://www.yourkit.com/youmonitor/). We thank them for granting us open source project licenses so that we can continue to deliver the best performance possible.
