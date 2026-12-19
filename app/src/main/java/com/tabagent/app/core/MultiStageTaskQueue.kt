package com.tabagent.app.core

/**
 * Multi-Stage Task Queue interface for compound commands.
 * Enforces a strict 10-step execution budget per stage to prevent runaway loops.
 */
interface MultiStageTaskQueue {

    companion object {
        const val MAX_STEPS_PER_STAGE = 10
    }

    enum class StageStatus {
        PENDING,
        RUNNING,
        AWAITING_CONFIRMATION,
        COMPLETED,
        BUDGET_EXCEEDED,
        CANCELLED,
        FAILED
    }

    data class TaskStep(
        val index: Int,
        val action: String,
        val detail: String,
        val success: Boolean
    )

    data class TaskStage(
        val id: String,
        val title: String,
        val requiresConfirmation: Boolean = false,
        val maxSteps: Int = MAX_STEPS_PER_STAGE
    )

    data class StageResult(
        val stageId: String,
        val status: StageStatus,
        val stepsExecuted: List<TaskStep>,
        val outputSummary: String
    )

    fun enqueue(stages: List<TaskStage>)
    fun cancelAll()
    fun activeStages(): List<TaskStage>

    suspend fun runNextStage(
        executor: suspend (stage: TaskStage, stepIndex: Int, priorSteps: List<TaskStep>) -> TaskStep
    ): StageResult?
}

/**
 * Sprint 1 lean sequential implementation enforcing MAX_STEPS_PER_STAGE (10).
 */
class DefaultMultiStageTaskQueue : MultiStageTaskQueue {

    private val queue = ArrayDeque<MultiStageTaskQueue.TaskStage>()

    @Volatile
    private var cancelled = false

    override fun enqueue(stages: List<MultiStageTaskQueue.TaskStage>) {
        cancelled = false
        queue.clear()
        queue.addAll(stages)
    }

    override fun cancelAll() {
        cancelled = true
        queue.clear()
    }

    override fun activeStages(): List<MultiStageTaskQueue.TaskStage> = queue.toList()

    override suspend fun runNextStage(
        executor: suspend (
            stage: MultiStageTaskQueue.TaskStage,
            stepIndex: Int,
            priorSteps: List<MultiStageTaskQueue.TaskStep>
        ) -> MultiStageTaskQueue.TaskStep
    ): MultiStageTaskQueue.StageResult? {
        if (cancelled) return null
        val stage = queue.removeFirstOrNull() ?: return null

        val budget = stage.maxSteps.coerceIn(1, MultiStageTaskQueue.MAX_STEPS_PER_STAGE)
        val executed = mutableListOf<MultiStageTaskQueue.TaskStep>()

        for (stepIdx in 1..budget) {
            if (cancelled) {
                return MultiStageTaskQueue.StageResult(
                    stageId = stage.id,
                    status = MultiStageTaskQueue.StageStatus.CANCELLED,
                    stepsExecuted = executed,
                    outputSummary = "Cancelled at step $stepIdx"
                )
            }
            val step = executor(stage, stepIdx, executed)
            executed.add(step)
            if (!step.success) {
                return MultiStageTaskQueue.StageResult(
                    stageId = stage.id,
                    status = MultiStageTaskQueue.StageStatus.FAILED,
                    stepsExecuted = executed,
                    outputSummary = step.detail
                )
            }
            if (step.action == "STAGE_DONE") {
                val finalStatus = if (stage.requiresConfirmation) {
                    MultiStageTaskQueue.StageStatus.AWAITING_CONFIRMATION
                } else {
                    MultiStageTaskQueue.StageStatus.COMPLETED
                }
                return MultiStageTaskQueue.StageResult(
                    stageId = stage.id,
                    status = finalStatus,
                    stepsExecuted = executed,
                    outputSummary = step.detail
                )
            }
        }

        return MultiStageTaskQueue.StageResult(
            stageId = stage.id,
            status = MultiStageTaskQueue.StageStatus.BUDGET_EXCEEDED,
            stepsExecuted = executed,
            outputSummary = "Stage '${stage.title}' reached max budget ($budget steps)."
        )
    }
}
