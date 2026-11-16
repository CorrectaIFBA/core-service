package io.correcta.assessment.api.messaging

/**
 * Assessment sessions between assessment-service and workspace-service.
 * Both services declare the whole topology (declarations are idempotent),
 * so a message published before the other side ever started is queued,
 * not dropped as unroutable.
 *
 *   session.ended      assessment-service -> workspace-service
 *                      The session finished without the student delivering it
 *                      (deadline, archive, faculty close): submit the latest drafts.
 *   session.delivered  workspace-service -> assessment-service
 *                      The student delivered and every workspace is submitted:
 *                      mark the session SUBMITTED.
 *
 * A message that keeps failing after the listener's retries goes to <queue>.dlq.
 */
object SessionMessaging {
  const val EXCHANGE = "correcta.assessment-sessions"
  const val DEAD_LETTER_EXCHANGE = "correcta.assessment-sessions.dlx"

  const val SESSION_ENDED_KEY = "session.ended"
  const val SESSION_DELIVERED_KEY = "session.delivered"

  const val SESSION_ENDED_QUEUE = "workspace-service.session-ended"
  const val SESSION_DELIVERED_QUEUE = "assessment-service.session-delivered"
}