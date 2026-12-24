package kt.fluxo.core.annotation

/**
 * The class to which this annotation is applied is thread-safe. This means that
 * no sequences of accesses (reads and writes to public fields, calls to public
 * methods) may put the object into an invalid state, regardless of the
 * interleaving of those actions by the runtime, and without requiring any
 * additional synchronization or coordination on the part of the caller.
 *
 * @see javax.annotation.concurrent.ThreadSafe
 * @see NotThreadSafe
 */
// NEVER a typealias to `javax.annotation.concurrent` on the JVM: consumers do not have that class,
// and R8 fails every minified Android app over the missing reference.
@MustBeDocumented
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS)
@Suppress("KDocUnresolvedReference", "GrazieInspection")
public annotation class ThreadSafe
