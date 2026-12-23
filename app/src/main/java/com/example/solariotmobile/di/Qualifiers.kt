package com.example.solariotmobile.di

import javax.inject.Qualifier

/**
 * [okhttp3.OkHttpClient] dedicated to Server-Sent Events streams (longer read timeout).
 * Without it, Hilt finds a provider by its return type. Both return OkHttpClient,
 * so without the annotation Hilt would see two answers to "give me an OkHttpClient".
 * It would stop the build with a duplicate-binding error.
 * It adds a label to the type.
 * For Hilt, OkHttpClient and @SseClient OkHttpClient become two separate keys
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SseClient

/** [okhttp3.OkHttpClient] for the public `/auth/...` endpoints: no access token, no automatic refresh. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AuthClient

/** DataStore holding the encrypted tokens, separate from the server settings. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AuthDataStore
