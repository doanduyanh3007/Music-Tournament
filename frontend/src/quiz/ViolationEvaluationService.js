/**
 * Violation Evaluation Pipeline:
 * Detection Signal -> Confidence Evaluation -> Duration Validation -> Violation Event -> Scoring.
 *
 * Ensures isolated spikes or low-confidence detections never unfairly penalize the player.
 */
export class ViolationEvaluationService {
  constructor(options = {}) {
    this.minConfidenceByRule = {
      NO_SINGING: options.singingConfidence ?? 0.72,
      NO_DANCING: options.dancingConfidence ?? 0.74,
      STILL_MODE: options.stillConfidence ?? 0.70,
      POKER_FACE: options.pokerConfidence ?? 0.78
    }
    this.minDurationMsByRule = {
      NO_SINGING: options.singingDurationMs ?? 1500,
      NO_DANCING: options.dancingDurationMs ?? 1600,
      STILL_MODE: options.stillDurationMs ?? 1300,
      POKER_FACE: options.pokerDurationMs ?? 1800
    }
    this.reset()
  }

  reset() {
    this.activeStreaks = new Map() // rule -> { startTime, peakConfidence, lastTimestamp, sampleCount }
    this.confirmedViolations = []
    this.signalHistory = []
  }

  /**
   * Processes a single detection frame/sample:
   * { rule: 'NO_SINGING' | 'NO_DANCING' | 'STILL_MODE' | 'POKER_FACE', confidence: 0..1, intensity: 0..1, timestamp: ms, detail?: string }
   */
  ingestSignal(signal) {
    if (!signal || !signal.rule) return null
    const now = typeof signal.timestamp === 'number' ? signal.timestamp : Date.now()
    const confidence = Math.max(0, Math.min(1, Number(signal.confidence) || 0))
    const intensity = Math.max(0, Math.min(1, Number(signal.intensity) || 0))
    const minConfidence = this.minConfidenceByRule[signal.rule] ?? 0.75
    const minDurationMs = this.minDurationMsByRule[signal.rule] ?? 1500

    this.signalHistory.push({
      rule: signal.rule,
      confidence,
      intensity,
      timestamp: now
    })
    if (this.signalHistory.length > 120) this.signalHistory.shift()

    // Stage 1: Confidence Evaluation
    if (confidence < minConfidence) {
      // Allow tiny 250ms grace gap before clearing streak
      const existing = this.activeStreaks.get(signal.rule)
      if (existing && now - existing.lastTimestamp > 350) {
        this.activeStreaks.delete(signal.rule)
      }
      return {
        stage: 'rejected_low_confidence',
        confidence,
        threshold: minConfidence,
        violated: false
      }
    }

    // Stage 2: Duration Validation
    const current = this.activeStreaks.get(signal.rule) || {
      startTime: now,
      lastTimestamp: now,
      peakConfidence: confidence,
      sampleCount: 0,
      triggered: false
    }

    // If gap since last high-confidence sample is too long, restart window
    if (now - current.lastTimestamp > 600) {
      current.startTime = now
      current.sampleCount = 0
      current.peakConfidence = confidence
      current.triggered = false
    }

    current.lastTimestamp = now
    current.sampleCount += 1
    current.peakConfidence = Math.max(current.peakConfidence, confidence)
    this.activeStreaks.set(signal.rule, current)

    const elapsedMs = now - current.startTime
    if (elapsedMs >= minDurationMs && current.sampleCount >= 3 && !current.triggered) {
      current.triggered = true
      const event = {
        id: `viol-${signal.rule}-${now}`,
        rule: signal.rule,
        confidence: Number(current.peakConfidence.toFixed(2)),
        durationMs: elapsedMs,
        detail: signal.detail || `Sustained ${signal.rule.replace('_', ' ').toLowerCase()} detected`,
        timestamp: now
      }
      this.confirmedViolations.push(event)
      return {
        stage: 'confirmed_violation',
        violated: true,
        event
      }
    }

    return {
      stage: 'accumulating_duration',
      elapsedMs,
      requiredMs: minDurationMs,
      confidence,
      violated: false
    }
  }

  hasViolated() {
    return this.confirmedViolations.length > 0
  }

  getConfirmedViolations() {
    return [...this.confirmedViolations]
  }
}
