package com.localbuzz.app.data.repository

import com.localbuzz.app.core.common.DispatcherProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Shared test fixture for this package's repository tests — a single,
 * non-private declaration (not one per file) since Kotlin top-level
 * `private` only restricts source-level access, not the underlying JVM
 * class name; two identically-named private classes in the same package
 * previously collided as a real `Redeclaration` error (see
 * PROJECT_STATE.md's Chunk 1 notes for the same issue with test fixtures). */
class FakeDispatcherProvider(dispatcher: CoroutineDispatcher = Dispatchers.Unconfined) : DispatcherProvider {
    override val io: CoroutineDispatcher = dispatcher
    override val default: CoroutineDispatcher = dispatcher
    override val main: CoroutineDispatcher = dispatcher
}
