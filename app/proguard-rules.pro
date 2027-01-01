# The source is public. Original names keep error reports readable without a mapping file for every release.
-dontobfuscate

# Optional dependencies of jsoup. Android uses java.util.regex instead.
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.annotations.**
