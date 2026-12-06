package dev.learning.vocabulary;

import java.time.Duration;

/**
 * Policy to define limits for the agent's run, including maximum model requests, tool executions, timeout, and estimated tokens.
 * Do not save or log any user data, as this policy is intended to be used in a secure and privacy-conscious manner.
 * @param maxModelRequests
 * @param maxToolExecutions
 * @param timeout
 * @param maxEstimatedTokens
 */
public record AgentRunPolicy(
        int maxModelRequests,
        int maxToolExecutions,
        Duration timeout,
        int maxEstimatedTokens) {
}
