# Le kit Spotify échange des messages lus par leur nom de champ : ne rien renommer.
-keep class com.spotify.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn com.spotify.**
