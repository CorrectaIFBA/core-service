package io.correcta.core.security

import org.aspectj.lang.JoinPoint
import org.aspectj.lang.reflect.MethodSignature
import org.springframework.aop.support.AopUtils
import org.springframework.core.annotation.AnnotatedElementUtils
import java.lang.reflect.Method

/**
 * Finds security annotations of an intercepted controller method.
 *
 * The annotations are looked up on the called method, the implementation and its interfaces, because the endpoints
 * are declared on interfaces.
 */
object SecurityAnnotations {

  /** First annotation of type [T] on the method behind [joinPoint], or null. */
  inline fun <reified T : Annotation> find(joinPoint: JoinPoint): T? = resolveMethodCandidates(joinPoint)
    .firstNotNullOfOrNull { AnnotatedElementUtils.findMergedAnnotation(it, T::class.java) }

  /** The called method, its most specific implementation and the matching interface methods. */
  fun resolveMethodCandidates(joinPoint: JoinPoint): List<Method> {
    val signature = joinPoint.signature as? MethodSignature ?: return emptyList()
    val method = signature.method
    val targetClass = joinPoint.target?.let { AopUtils.getTargetClass(it) }

    val candidates = linkedSetOf<Method>()
    candidates.add(method)

    if (targetClass != null) {
      candidates.add(AopUtils.getMostSpecificMethod(method, targetClass))
      targetClass.findMatchingMethod(method)?.let(candidates::add)

      targetClass.interfaces
        .mapNotNull { it.findMatchingMethod(method) }
        .forEach(candidates::add)
    }

    method.declaringClass.interfaces
      .mapNotNull { it.findMatchingMethod(method) }
      .forEach(candidates::add)

    return candidates.toList()
  }

  private fun Class<*>.findMatchingMethod(method: Method): Method? = methods.firstOrNull {
    it.name == method.name && it.parameterTypes.contentEquals(method.parameterTypes)
  }
}