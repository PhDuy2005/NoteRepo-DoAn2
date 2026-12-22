package com.uit.se.doan2.edumate.planning.provider;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.PreDestroy;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Role;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.MultiAgentDelegationParser.ArgumentProblem;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

/** Supervisor controls a bounded, run-local pool of verifier-backed candidates. */
@Component
public final class MultiAgentPlanningStrategy implements PlanningStrategy {
    public static final String PROMPT_VERSION = "w6.4-multi-agent-v3";
    private static final String SUPERVISOR_ROLE = "supervisor";
    private static final String ERROR = "error";
    private static final String CODE = "code";
    private static final String ROLE = "role";
    private static final String INVOCATION_ID = "invocation_id";
    private static final String DELEGATION = "delegation";
    private static final String DELEGATION_FAILED = "DELEGATION_FAILED";
    private static final String SUPERVISOR = "Delegate planning or critique, then submit a verified candidate. "
            + "For initial planning, delegate exactly one PLANNER job with no references. "
            + "candidateRef, attemptRef, and critiqueRef are opaque values issued by backend tools in this run. "
            + "Use only exact references returned by those tools. Never invent, guess, modify, or reuse "
            + "a reference from another run. A candidateRef is issued only after verification. "
            + "With a verified candidate you may submit, critique, repair, or delegate in parallel. "
            + "For parallel work provide one PLANNER and one CRITIC using the same verified candidateRef. "
            + "Compare verified candidate summaries; priorityMinutes follow eligible task priority order, "
            + "compare the first differing entry; larger values follow the W5 priority comparator. "
            + "priorityTruncated indicates an omitted tail. Consider unmet demand and verifier warnings. "
            + "You may select any verified candidate. For Planner repair, use the attemptRef returned for "
            + "a rejected validation, or a candidateRef with its matching critiqueRef if available.";
    private static final String PLANNER = "Use snapshot facts and validate_plan to propose a schedule. "
            + "Never submit a plan. Respect all returned verifier errors and validated critique feedback.";
    private static final String CRITIC = "Report one structured observation for the supplied "
            + "verified candidate reference.";
    private static final String DELEGATE_SCHEMA = "{\"type\":\"object\",\"properties\":{\"jobs\":{\"type\":\"array\","
            + "\"minItems\":1,\"maxItems\":2,\"items\":{\"type\":\"object\",\"properties\":{"
            + "\"role\":{\"type\":\"string\","
            + "\"enum\":[\"PLANNER\",\"CRITIC\"]},"
            + "\"candidateRef\":{\"type\":\"string\",\"maxLength\":38,\"description\":"
            + "\"Copy the opaque reference from a verified candidate returned in this run. Omit for initial "
            + "planning. Required for CRITIC and both jobs in a parallel pair.\"},"
            + "\"attemptRef\":{\"type\":\"string\",\"maxLength\":38,\"description\":"
            + "\"For PLANNER repair only. Copy the opaque reference returned by a rejected validation "
            + "in this run.\"},"
            + "\"critiqueRef\":{\"type\":\"string\",\"maxLength\":38,\"description\":"
            + "\"For PLANNER repair only. Copy the opaque critique reference returned in this run "
            + "for the same candidateRef.\"}},\"required\":[\"role\"],"
            + "\"additionalProperties\":false}}},\"required\":[\"jobs\"],\"additionalProperties\":false}";
    private static final String SUBMIT_SCHEMA = "{\"type\":\"object\",\"properties\":{"
            + "\"candidateRef\":{\"type\":\"string\","
            + "\"maxLength\":38,\"description\":\"Copy the opaque reference returned for a verified candidate "
            + "in this run.\"}},\"required\":[\"candidateRef\"],\"additionalProperties\":false}";
    private static final List<ToolCallback> SUPERVISOR_TOOLS = List.of(
            callback("delegate", DELEGATE_SCHEMA), callback("submit_plan", SUBMIT_SCHEMA));
    private final PlanningNativeTransport transport;
    private final TraceRecorder trace;
    private final ExecutorService children = new java.util.concurrent.ThreadPoolExecutor(0, 64, 60L, TimeUnit.SECONDS,
            new java.util.concurrent.SynchronousQueue<>(), r -> {
                Thread t = new Thread(r, "planning-child");
                t.setDaemon(true);
                return t;
            });
    private Semaphore slots;
    private int slotCount;
    private final java.util.concurrent.atomic.AtomicBoolean shuttingDown =
            new java.util.concurrent.atomic.AtomicBoolean();
    private final Map<String, PlanningExecutionContext> activeChildren = new java.util.HashMap<>();

    public MultiAgentPlanningStrategy(PlanningProvider provider, TraceRecorder trace) {
        this.transport = provider.nativeTransport();
        this.trace = trace;
    }

    public static String promptHash() {
        return PlanningProviderConfiguration.identity(SUPERVISOR + PLANNER + CRITIC
                + DELEGATE_SCHEMA + SUBMIT_SCHEMA + MultiAgentTools.contract());
    }

    @PreDestroy
    public synchronized void shutdown() {
        shuttingDown.set(true);
        activeChildren.forEach((invocation, context) -> {
            context.recordStopReason(DELEGATION_FAILED);
            context.cancelTransport(invocation);
        });
        children.shutdownNow();
    }

    public PlanningStrategyType type() {
        return PlanningStrategyType.MULTI_AGENT;
    }

    public String provenance() {
        return "AI";
    }

    public boolean usesModel() {
        return true;
    }

    public String failureReason() {
        return "PROVIDER_FAILED";
    }

    public boolean fallbackOnFailure() {
        return true;
    }

    private static ToolCallback callback(String name, String schema) {
        var definition = ToolDefinition.builder().name(name).description(name).inputSchema(schema).build();
        return new ToolCallback() {
            public ToolDefinition getToolDefinition() {
                return definition;
            }
            public String call(String args) {
                throw new UnsupportedOperationException();
            }
        };
    }

    private synchronized Semaphore slots(int count) {
        if (slots == null) {
            slotCount = count;
            slots = new Semaphore(count);
        }
        return slotCount == count ? slots : null;
    }

    public PlanningEngine.Result execute(PlanningSnapshot snapshot, PlanningExecutionContext context) {
        if (!ready(context)) {
            return null;
        }
        var tools = new MultiAgentTools(snapshot, context);
        var history = new ArrayList<Message>(List.of(
                new SystemMessage(SUPERVISOR), new UserMessage(tools.userContext())));
        var ids = new HashSet<String>();
        String supervisorId = java.util.UUID.randomUUID().toString();
        int[] delegationCounts = {0, 0};
        for (int i = 0; i < context.multiAgentPolicy().maxSupervisorTurns() && context.computeOpen(); i++) {
            var call = supervisorCall(history, context, ids, supervisorId);
            if (call == null) {
                break;
            }
            var turn = handleSupervisor(call, tools, context, supervisorId, delegationCounts);
            if (turn.result() != null) {
                return turn.result();
            }
            if (turn.reply() == null) {
                return null;
            }
            append(history, call, turn.reply());
        }
        context.recordStopReason("SUPERVISOR_STOPPED");
        return null;
    }

    private ToolCall supervisorCall(
            List<Message> history, PlanningExecutionContext context, Set<String> ids, String invocation) {
        context.getProgress().jobStarted(invocation, Role.SUPERVISOR, false);
        try {
            return MultiAgentDelegationParser.next(transport, history, SUPERVISOR_TOOLS, context, trace,
                    SUPERVISOR_ROLE, ids, invocation, null);
        } finally {
            context.getProgress().jobFinished(invocation);
        }
    }

    private record SupervisorTurn(PlanningEngine.Result result, String reply) { }

    private SupervisorTurn handleSupervisor(AssistantMessage.ToolCall call, MultiAgentTools tools,
            PlanningExecutionContext context, String supervisorId, int[] counts) {
        try {
            var args = SingleAgentTools.JSON.readTree(call.arguments());
            if ("submit_plan".equals(call.name())) {
                var candidate = MultiAgentDelegationParser.candidateToSubmit(args, tools);
                var result = context.trySubmitCandidate(candidate) ? candidate : null;
                return new SupervisorTurn(result, json(Map.of(CODE, "UNKNOWN_CANDIDATE")));
            }
            if ("delegate".equals(call.name())) {
                String reply = supervisorDelegate(args, tools, context, supervisorId, counts);
                if (reply == null) {
                    context.recordStopReason(DELEGATION_FAILED);
                }
                return new SupervisorTurn(null, reply);
            }
            context.recordStopReason("PROTOCOL_ERROR");
            return new SupervisorTurn(null, null);
        } catch (MultiAgentDelegationParser.RoleLimit limit) {
            var planners = limit.jobs().stream().map(job -> job.role() == MultiAgentTools.Role.PLANNER).toList();
            trace.record(context.traceContext(), DELEGATION, "rejected", Map.of(ROLE, SUPERVISOR_ROLE,
                    INVOCATION_ID, supervisorId, ERROR, context.multiRoleLimitReason(planners)));
            return new SupervisorTurn(null, json(Map.of(CODE, "BUDGET_DENIED")));
        } catch (MultiAgentDelegationParser.InvalidReference invalid) {
            return new SupervisorTurn(null, MultiAgentDelegationParser.invalidArguments(tools, invalid.problem()));
        } catch (RuntimeException invalid) {
            return new SupervisorTurn(null,
                    MultiAgentDelegationParser.invalidArguments(tools, ArgumentProblem.INVALID_TOOL_ARGUMENTS));
        }
    }

    private boolean ready(PlanningExecutionContext context) {
        return !shuttingDown.get() && transport != null && context.multiAgentPolicy() != null
                && context.agentPolicy() != null;
    }

    private String supervisorDelegate(tools.jackson.databind.JsonNode args, MultiAgentTools tools,
            PlanningExecutionContext context, String supervisorId, int[] counts) {
        List<Job> parsed = MultiAgentDelegationParser.parse(args, tools, context.multiAgentPolicy(),
                counts[0], counts[1]);
        String reply = delegate(parsed, tools, context, supervisorId);
        if (reply != null && !reply.contains("\"BUSY\"") && !reply.contains("\"BUDGET_DENIED\"")) {
            counts[0] += (int) parsed.stream().filter(job -> job.role() == MultiAgentTools.Role.PLANNER).count();
            counts[1] += (int) parsed.stream().filter(job -> job.role() == MultiAgentTools.Role.CRITIC).count();
        }
        return reply;
    }

    record Job(MultiAgentTools.Role role, String ref, int ordinal, String critiqueRef) {
        Job(MultiAgentTools.Role role, String ref, int ordinal) {
            this(role, ref, ordinal, null);
        }
    }
    private String delegate(List<Job> jobs, MultiAgentTools tools, PlanningExecutionContext context, String parent) {
        Semaphore permit = slots(context.multiAgentPolicy().appSlots());
        if (permit == null || !permit.tryAcquire(jobs.size())) {
            trace.record(context.traceContext(), DELEGATION, "rejected",
                    Map.of(ROLE, SUPERVISOR_ROLE, INVOCATION_ID, parent, ERROR, "BUSY"));
            return json(Map.of(CODE, "BUSY"));
        }
        var planners = jobs.stream().map(job -> job.role() == MultiAgentTools.Role.PLANNER).toList();
        var batch = context.reserveMultiDelegationBatch(planners);
        var grants = batch.grants();
        if (grants.isEmpty()) {
            permit.release(jobs.size());
            trace.record(context.traceContext(), DELEGATION, "rejected",
                    Map.of(ROLE, SUPERVISOR_ROLE, INVOCATION_ID, parent, ERROR,
                            batch.denial()));
            return json(Map.of(CODE, "BUDGET_DENIED"));
        }
        var barrier = new CountDownLatch(1);
        var accepted = new java.util.concurrent.atomic.AtomicBoolean();
        var futures = new ArrayList<Future<String>>();
        var claimed = new ArrayList<java.util.concurrent.atomic.AtomicBoolean>();
        var invocations = new ArrayList<String>();
        try {
            for (int i = 0; i < jobs.size(); i++) {
                Job job = jobs.get(i);
                String invocation = java.util.UUID.randomUUID().toString();
                invocations.add(invocation);
                var started = new java.util.concurrent.atomic.AtomicBoolean();
                claimed.add(started);
                var task = new ChildTask(job, tools, context, invocation, parent, started, barrier, accepted,
                        grants.get(i), permit);
                futures.add(children.submit(() -> runChildTask(task)));
            }
            accepted.set(true);
            barrier.countDown();
            var results = MultiAgentChildResults.await(futures, context);
            return json(Map.of(CODE, "OK", "results", results));
        } catch (Exception failure) {
            recordBatchFailure(context, accepted.get(), planners);
            traceBatchFailure(context, parent, failure);
            cancelChildren(new BatchState(jobs, grants, futures, claimed, invocations, permit), context, parent);
            if (failure instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return !accepted.get() && failure instanceof java.util.concurrent.RejectedExecutionException
                    ? json(Map.of(CODE, "BUSY")) : null;
        } finally {
            barrier.countDown();
        }
    }

    private void traceBatchFailure(PlanningExecutionContext context, String parent, Exception failure) {
        String reason = failure instanceof java.util.concurrent.RejectedExecutionException
                ? "EXECUTOR_REJECTED" : DELEGATION_FAILED;
        trace.record(context.traceContext(), DELEGATION, "failed",
                Map.of(ROLE, SUPERVISOR_ROLE, INVOCATION_ID, parent, ERROR, reason));
    }

    private static void recordBatchFailure(PlanningExecutionContext context, boolean accepted,
            List<Boolean> planners) {
        if (accepted) {
            context.recordStopReason(DELEGATION_FAILED);
        } else {
            context.rollbackMultiDelegationBatch(planners);
        }
    }

    private record ChildTask(Job job, MultiAgentTools tools, PlanningExecutionContext context,
            String invocation, String parent, java.util.concurrent.atomic.AtomicBoolean started,
            CountDownLatch barrier, java.util.concurrent.atomic.AtomicBoolean accepted,
            AutoCloseable grant, Semaphore permit) { }

    private String runChildTask(ChildTask task) throws InterruptedException {
        if (!task.started().compareAndSet(false, true)) {
            return null;
        }
        try {
            task.barrier().await();
            if (!task.accepted().get() || !registerChild(task.invocation(), task.context())) {
                return null;
            }
            boolean planner = task.job().role() == MultiAgentTools.Role.PLANNER;
            task.context().getProgress().jobStarted(task.invocation(), planner ? Role.PLANNER : Role.CRITIC,
                    planner && task.job().ref() != null);
            trace.record(task.context().traceContext(), DELEGATION, "started",
                    Map.of(ROLE, task.job().role().name().toLowerCase(java.util.Locale.ROOT),
                            INVOCATION_ID, task.invocation(), "parent_id", task.parent()));
            return child(task.job(), task.tools(), task.context(), task.invocation(), task.parent());
        } finally {
            task.context().getProgress().jobFinished(task.invocation());
            unregisterChild(task.invocation());
            close(task.grant());
            task.permit().release();
        }
    }

    private record BatchState(List<Job> jobs, List<AutoCloseable> grants, List<Future<String>> futures,
            List<java.util.concurrent.atomic.AtomicBoolean> claimed, List<String> invocations, Semaphore permit) { }

    private void cancelChildren(BatchState state, PlanningExecutionContext context, String parent) {
        for (int i = 0; i < state.futures().size(); i++) {
            context.cancelTransport(state.invocations().get(i));
            if (state.futures().get(i).cancel(true)) {
                context.getProgress().jobCancelled(state.invocations().get(i));
                trace.record(context.traceContext(), DELEGATION, "cancelled",
                        Map.of(ROLE, state.jobs().get(i).role().name().toLowerCase(java.util.Locale.ROOT),
                                INVOCATION_ID, state.invocations().get(i), "parent_id", parent,
                                ERROR, context.computeOpen() ? DELEGATION_FAILED : "COMPUTE_DEADLINE"));
            }
            if (state.claimed().get(i).compareAndSet(false, true)) {
                close(state.grants().get(i));
                state.permit().release();
            }
        }
        for (int i = state.futures().size(); i < state.grants().size(); i++) {
            close(state.grants().get(i));
            state.permit().release();
        }
    }

    private synchronized boolean registerChild(String invocation, PlanningExecutionContext context) {
        if (shuttingDown.get()) {
            return false;
        }
        activeChildren.put(invocation, context);
        return true;
    }

    private synchronized void unregisterChild(String invocation) {
        activeChildren.remove(invocation);
    }

    private String child(Job job, MultiAgentTools tools, PlanningExecutionContext context,
            String invocation, String parent) {
        var history = childHistory(job, tools);
        var ids = new HashSet<String>();
        int limit = job.role() == MultiAgentTools.Role.PLANNER
                ? context.multiAgentPolicy().maxPlannerTurns() : context.multiAgentPolicy().maxCriticTurns();
        for (int i = 0; i < limit && context.computeOpen(); i++) {
            var call = MultiAgentDelegationParser.next(transport, history, tools.callbacks(job.role()), context,
                    trace, job.role().name().toLowerCase(java.util.Locale.ROOT), ids, invocation, parent);
            if (call == null) {
                return null;
            }
            String result = dispatchChild(job, call, tools, context);
            if (result == null) {
                return null;
            }
            if (MultiAgentChildResults.isFinalTool(call.name())) {
                return result;
            }
            append(history, call, result);
        }
        return null;
    }

    private static ArrayList<Message> childHistory(Job job, MultiAgentTools tools) {
        String instructions = job.role() == MultiAgentTools.Role.PLANNER ? PLANNER : CRITIC;
        String details = job.ref() == null ? "" : "\nVerified context: " + json(tools.repairContext(job.ref()));
        if (job.critiqueRef() != null) {
            details += "\nValidated critique: " + json(tools.critiqueContext(job.critiqueRef(), job.ref()));
        }
        return new ArrayList<>(List.of(new SystemMessage(instructions),
                new UserMessage(tools.userContext() + details)));
    }

    private synchronized String dispatchChild(Job job, AssistantMessage.ToolCall call,
            MultiAgentTools tools, PlanningExecutionContext context) {
        if (shuttingDown.get() || Thread.currentThread().isInterrupted()) {
            context.recordStopReason(DELEGATION_FAILED);
            return null;
        }
        String result = tools.dispatch(job.role(), call.name(), call.arguments(), job.ordinal(), job.ref());
        if (!MultiAgentChildResults.successful(call.name(), result)) {
            context.recordStopReason(DELEGATION_FAILED);
            return null;
        }
        return result;
    }

    private static void append(List<Message> history, AssistantMessage.ToolCall call, String response) {
        history.add(AssistantMessage.builder().content("").toolCalls(List.of(call)).build());
        history.add(ToolResponseMessage.builder().responses(List.of(
                new ToolResponseMessage.ToolResponse(call.id(), call.name(), response))).build());
    }
    private static String json(Object value) {
        return SingleAgentTools.JSON.writeValueAsString(value);
    }
    private static void close(AutoCloseable value) {
        try {
            value.close();
        } catch (Exception ignored) {
            // A reservation release does not throw in production.
        }
    }
}
