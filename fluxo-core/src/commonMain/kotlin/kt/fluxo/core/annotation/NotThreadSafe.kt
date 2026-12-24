package kt.fluxo.core.annotation

/**
 * The class to which this annotation is applied is not thread-safe. This
 * annotation primarily exists for clarifying the non-thread-safety of a class
 * that might otherwise be assumed to be thread-safe, despite the fact that it
 * is a bad idea to assume a class is thread-safe without good reason.
 *
 * @see javax.annotation.concurrent.NotThreadSafe
 * @see ThreadSafe
 */
// NEVER a typealias to `javax.annotation.concurrent` on the JVM: consumers do not have that class,
// and R8 fails every minified Android app over the missing reference.
@MustBeDocumented
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS)
@Suppress("KDocUnresolvedReference", "GrazieInspection")
public annotation class NotThreadSafe
