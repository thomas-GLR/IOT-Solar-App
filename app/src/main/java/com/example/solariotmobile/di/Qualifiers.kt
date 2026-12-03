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
