# Libraries used here (Ktor, kotlinx.serialization, SQLDelight, Koin, ML Kit) ship their own
# consumer rules. Only silence warnings for optional JVM classes Ktor references but Android lacks.
-dontwarn org.slf4j.impl.StaticLoggerBinder
-dontwarn java.lang.management.**
