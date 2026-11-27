package com.maritime.cargotrimming.data

import kotlin.math.abs

enum class TrimDirection(val labelVi: String, val labelEn: String, val sign: Double) {
    BY_STERN("Lái (By Stern +)", "By Stern (+)", 1.0),
    BY_HEAD("Mũi (By Head -)", "By Head (-)", -1.0),
    EVEN_KEEL("Cân bằng (Even Keel 0)", "Even Keel (0)", 0.0)
}

enum class LcgReferenceMode(val title: String, val description: String) {
    AP_OR_MIDSHIP(
        "Hệ tọa độ chuẩn (AP / Midship +Fwd)",
        "Tọa độ tăng dần về phía Mũi (Fwd > Aft). Ví dụ: Tính từ đường vuông góc lái (AP) hoặc Giữa tàu (+Fwd / -Aft)."
    ),
    MIDSHIP_AFT_POSITIVE(
        "Từ Giữa tàu (+Aft / -Fwd)",
        "Tọa độ dương (+) về phía Lái (Aft), âm (-) về phía Mũi (Fwd)."
    )
}

data class TwoHoldInput(
    val totalCargoWeight: Double, // W (MT)
    val mtc: Double,              // MTC (t.m/cm)
    val tpc: Double,              // TPC (t/cm)
    val lcf: Double,              // LCF (m)
    val lbp: Double,              // LBP (m) - optional/default 180m for draft split
    val initialDraftFwd: Double?, // Optional initial Df (m)
    val initialDraftAft: Double?, // Optional initial Da (m)
    val actualTrimValue: Double,  // Actual Trim magnitude (m)
    val actualTrimDir: TrimDirection,
    val requiredTrimValue: Double,// Required Trim magnitude (m)
    val requiredTrimDir: TrimDirection,
    val hold1Name: String,
    val hold1Lcg: Double,         // LCG 1 (m)
    val hold2Name: String,
    val hold2Lcg: Double,         // LCG 2 (m)
    val referenceMode: LcgReferenceMode = LcgReferenceMode.AP_OR_MIDSHIP
)

data class TwoHoldResult(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val signedActualTrimM: Double = 0.0,
    val signedRequiredTrimM: Double = 0.0,
    val requiredTrimChangeM: Double = 0.0,   // Delta Trim (m) (+ means increase stern trim)
    val requiredTrimChangeCm: Double = 0.0,  // Delta Trim (cm)
    val requiredTrimmingMomentTm: Double = 0.0, // Delta Trim (cm) * MTC
    val hold1ArmFromLcf: Double = 0.0,       // Lever arm d1 (m, +Aft of LCF)
    val hold2ArmFromLcf: Double = 0.0,       // Lever arm d2 (m, +Aft of LCF)
    val requiredEffectiveArm: Double = 0.0,  // Required d_eff (m, +Aft of LCF)
    val requiredCargoLcg: Double = 0.0,      // Target combined LCG (m)
    val weightHold1: Double = 0.0,           // W1 (MT)
    val weightHold2: Double = 0.0,           // W2 (MT)
    val meanSinkageCm: Double = 0.0,         // W / TPC (cm)
    val meanSinkageM: Double = 0.0,          // (W / TPC) / 100 (m)
    val trimChangeAftM: Double = 0.0,
    val trimChangeFwdM: Double = 0.0,
    val deltaDraftAftM: Double = 0.0,
    val deltaDraftFwdM: Double = 0.0,
    val finalDraftAftM: Double? = null,
    val finalDraftFwdM: Double? = null,
    val warningMessage: String? = null
)

/**
 * Trimming Table Entry for a Cargo Hold:
 * Standard ship's Trimming Table gives change of draft Forward (dDf) and Aft (dDa)
 * per 100 MT (or 1,000 MT) loaded in each hold.
 */
data class HoldTrimTableEntry(
    val holdName: String,
    val deltaFwdPerUnitM: Double, // Change in Fwd draft (m) per unit weight (e.g., per 100 MT)
    val deltaAftPerUnitM: Double  // Change in Aft draft (m) per unit weight (e.g., per 100 MT)
) {
    // Change of trim (by stern +) per unit weight (m): dTrim = dDa - dDf
    val deltaTrimPerUnitM: Double
        get() = deltaAftPerUnitM - deltaFwdPerUnitM
}

enum class ThreeHoldConstraintType(val title: String, val subtitle: String) {
    FIXED_ONE_HOLD(
        "Cố định khối lượng 1 hầm",
        "Nhập khối lượng cố định cho 1 trong 3 hầm (ví dụ Hầm giữa), tính 2 hầm còn lại"
    ),
    RATIO_TWO_HOLDS(
        "Tỷ lệ phân bổ giữa 2 hầm",
        "Đặt tỷ lệ khối lượng giữa 2 hầm (ví dụ W1 : W2 = 40% : 60%), giải 3 phương trình"
    ),
    TARGET_FINAL_FWD_OR_AFT_DRAFT(
        "Đạt Mớn nước Mũi/Lái giới hạn",
        "Giải hệ 3 ẩn (W1, W2, W3) từ Tổng hàng W, Trim yêu cầu và Mớn nước/Độ lún cụ thể"
    )
}

data class ThreeHoldInput(
    val totalCargoWeight: Double,       // W (MT)
    val tableUnitWeight: Double = 100.0,// Default per 100 MT (can be 100 or 1000 MT)
    val initialDraftFwd: Double,        // Initial Df (m)
    val initialDraftAft: Double,        // Initial Da (m)
    val requiredTrimValue: Double,      // Target Final Trim magnitude (m)
    val requiredTrimDir: TrimDirection,
    val hold1: HoldTrimTableEntry,
    val hold2: HoldTrimTableEntry,
    val hold3: HoldTrimTableEntry,
    val constraintType: ThreeHoldConstraintType = ThreeHoldConstraintType.FIXED_ONE_HOLD,
    // For FIXED_ONE_HOLD: index 0, 1, or 2 and fixed weight (MT)
    val fixedHoldIndex: Int = 1,        // Default Hold 2 (middle hold)
    val fixedHoldWeight: Double = 0.0,
    // For RATIO_TWO_HOLDS: ratio between Hold A and Hold B (e.g. Hold 1 / Hold 2 = ratioA : ratioB)
    val ratioHoldAIndex: Int = 0,
    val ratioHoldBIndex: Int = 1,
    val ratioA: Double = 50.0,
    val ratioB: Double = 50.0
)

data class HoldAllocationDetail(
    val holdName: String,
    val weightMt: Double,
    val percentage: Double,
    val deltaDraftFwdM: Double,
    val deltaDraftAftM: Double,
    val deltaTrimM: Double
)

data class ThreeHoldResult(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val initialTrimM: Double = 0.0,
    val targetFinalTrimM: Double = 0.0,
    val requiredTrimChangeM: Double = 0.0,
    val requiredTrimChangeCm: Double = 0.0,
    val allocations: List<HoldAllocationDetail> = emptyList(),
    val totalDeltaFwdM: Double = 0.0,
    val totalDeltaAftM: Double = 0.0,
    val finalDraftFwdM: Double = 0.0,
    val finalDraftAftM: Double = 0.0,
    val finalMeanDraftM: Double = 0.0,
    val finalTrimM: Double = 0.0,
    val warningMessage: String? = null
)

object CargoTrimmingCalculator {

    /**
     * Mode 1: 2-Hold Cargo Trimming using LCG, Actual Trim, Required Trim, MTC, TPC, LCF
     */
    fun calculateTwoHold(input: TwoHoldInput): TwoHoldResult {
        if (input.totalCargoWeight <= 0.0) {
            return TwoHoldResult(isValid = false, errorMessage = "Tổng lượng hàng (W) phải lớn hơn 0 MT.")
        }
        if (input.mtc <= 0.0) {
            return TwoHoldResult(isValid = false, errorMessage = "MTC (MCTC) phải lớn hơn 0.")
        }
        if (abs(input.hold1Lcg - input.hold2Lcg) < 1e-6) {
            return TwoHoldResult(isValid = false, errorMessage = "LCG của 2 hầm không được trùng nhau.")
        }

        // 1. Signed trims (Stern = +, Head = -)
        val actualTrimM = when (input.actualTrimDir) {
            TrimDirection.EVEN_KEEL -> 0.0
            else -> abs(input.actualTrimValue) * input.actualTrimDir.sign
        }
        val requiredTrimM = when (input.requiredTrimDir) {
            TrimDirection.EVEN_KEEL -> 0.0
            else -> abs(input.requiredTrimValue) * input.requiredTrimDir.sign
        }

        // 2. Required Change of Trim: Delta Trim = Trim_req - Trim_act (+ means more trim by stern)
        val deltaTrimM = requiredTrimM - actualTrimM
        val deltaTrimCm = deltaTrimM * 100.0

        // 3. Required Trimming Moment (t.m): M_trim = Delta_Trim(cm) * MTC
        // Positive M_trim => requires aft trimming moment (weight shifted aft of LCF)
        val trimmingMomentTm = deltaTrimCm * input.mtc

        // 4. Lever arm from LCF (+ when Aft of LCF, producing + stern trim)
        // In AP_OR_MIDSHIP (+Fwd): coordinate increases Forward, so Aft of LCF means LCG < LCF -> arm = LCF - LCG
        // In MIDSHIP_AFT_POSITIVE (+Aft): coordinate increases Aft, so Aft of LCF means LCG > LCF -> arm = LCG - LCF
        fun armAftOfLcf(lcg: Double): Double {
            return when (input.referenceMode) {
                LcgReferenceMode.AP_OR_MIDSHIP -> input.lcf - lcg
                LcgReferenceMode.MIDSHIP_AFT_POSITIVE -> lcg - input.lcf
            }
        }

        val d1 = armAftOfLcf(input.hold1Lcg)
        val d2 = armAftOfLcf(input.hold2Lcg)
        val requiredEffectiveArm = trimmingMomentTm / input.totalCargoWeight

        val requiredCargoLcg = when (input.referenceMode) {
            LcgReferenceMode.AP_OR_MIDSHIP -> input.lcf - requiredEffectiveArm
            LcgReferenceMode.MIDSHIP_AFT_POSITIVE -> input.lcf + requiredEffectiveArm
        }

        // 5. Solve linear system:
        // W1 + W2 = W
        // W1 * LCG1 + W2 * LCG2 = W * LCG_req  (equivalent to W1 * d1 + W2 * d2 = trimmingMomentTm)
        val w1 = input.totalCargoWeight * (requiredCargoLcg - input.hold2Lcg) / (input.hold1Lcg - input.hold2Lcg)
        val w2 = input.totalCargoWeight - w1

        // 6. Mean Sinkage and Draft changes
        val sinkageCm = if (input.tpc > 0.0) input.totalCargoWeight / input.tpc else 0.0
        val sinkageM = sinkageCm / 100.0

        // Standard maritime approximation for draft change distribution using LCF and LBP
        val lbp = if (input.lbp > 0.0) input.lbp else 180.0
        // If LCF is near LBP/2 (from AP) or near 0 (from midship), distribute trim change half/half if LBP not aligned,
        // or exact if LCF is from AP (0..LBP):
        val aftRatio = if (input.referenceMode == LcgReferenceMode.AP_OR_MIDSHIP && input.lcf in 10.0..(lbp - 10.0)) {
            input.lcf / lbp
        } else {
            0.5
        }
        val fwdRatio = 1.0 - aftRatio

        val trimChangeAftM = deltaTrimM * aftRatio
        val trimChangeFwdM = -deltaTrimM * fwdRatio

        val deltaDraftAftM = sinkageM + trimChangeAftM
        val deltaDraftFwdM = sinkageM + trimChangeFwdM

        val finalDraftFwd = input.initialDraftFwd?.let { it + deltaDraftFwdM }
        val finalDraftAft = input.initialDraftAft?.let { it + deltaDraftAftM }

        val warning = if (w1 < 0.0 || w2 < 0.0) {
            "Cảnh báo: LCG yêu cầu (${String.format("%.2f", requiredCargoLcg)} m) nằm ngoài khoảng LCG của 2 hầm (${String.format("%.2f", input.hold1Lcg)} m và ${String.format("%.2f", input.hold2Lcg)} m). Không thể đạt Trim yêu cầu nếu chỉ xếp hàng vào 2 hầm này (một hầm mang giá trị âm)."
        } else null

        return TwoHoldResult(
            isValid = true,
            signedActualTrimM = actualTrimM,
            signedRequiredTrimM = requiredTrimM,
            requiredTrimChangeM = deltaTrimM,
            requiredTrimChangeCm = deltaTrimCm,
            requiredTrimmingMomentTm = trimmingMomentTm,
            hold1ArmFromLcf = d1,
            hold2ArmFromLcf = d2,
            requiredEffectiveArm = requiredEffectiveArm,
            requiredCargoLcg = requiredCargoLcg,
            weightHold1 = w1,
            weightHold2 = w2,
            meanSinkageCm = sinkageCm,
            meanSinkageM = sinkageM,
            trimChangeAftM = trimChangeAftM,
            trimChangeFwdM = trimChangeFwdM,
            deltaDraftAftM = deltaDraftAftM,
            deltaDraftFwdM = deltaDraftFwdM,
            finalDraftAftM = finalDraftAft,
            finalDraftFwdM = finalDraftFwd,
            warningMessage = warning
        )
    }

    /**
     * Mode 2: 3-Hold Cargo Trimming using Trimming Table
     */
    fun calculateThreeHold(input: ThreeHoldInput): ThreeHoldResult {
        if (input.totalCargoWeight <= 0.0) {
            return ThreeHoldResult(isValid = false, errorMessage = "Tổng lượng hàng (W) phải lớn hơn 0 MT.")
        }
        if (input.tableUnitWeight <= 0.0) {
            return ThreeHoldResult(isValid = false, errorMessage = "Đơn vị bảng Trimming Table phải lớn hơn 0 (ví dụ: 100 MT).")
        }

        val initialTrimM = input.initialDraftAft - input.initialDraftFwd
        val targetFinalTrimM = when (input.requiredTrimDir) {
            TrimDirection.EVEN_KEEL -> 0.0
            else -> abs(input.requiredTrimValue) * input.requiredTrimDir.sign
        }
        val requiredTrimChangeM = targetFinalTrimM - initialTrimM
        val requiredTrimChangeCm = requiredTrimChangeM * 100.0

        val holds = listOf(input.hold1, input.hold2, input.hold3)
        // Trim change per 1 MT for each hold (m/MT)
        val t = holds.map { it.deltaTrimPerUnitM / input.tableUnitWeight }
        val f = holds.map { it.deltaFwdPerUnitM / input.tableUnitWeight }
        val a = holds.map { it.deltaAftPerUnitM / input.tableUnitWeight }

        val weights = DoubleArray(3)

        when (input.constraintType) {
            ThreeHoldConstraintType.FIXED_ONE_HOLD -> {
                val fixedIdx = input.fixedHoldIndex.coerceIn(0, 2)
                val wFixed = input.fixedHoldWeight
                weights[fixedIdx] = wFixed

                val otherIndices = (0..2).filter { it != fixedIdx }
                val idxA = otherIndices[0]
                val idxB = otherIndices[1]

                val remainingWeight = input.totalCargoWeight - wFixed
                val remainingTrimChangeM = requiredTrimChangeM - wFixed * t[fixedIdx]

                val denom = t[idxA] - t[idxB]
                if (abs(denom) < 1e-9) {
                    return ThreeHoldResult(
                        isValid = false,
                        errorMessage = "Hệ số thay đổi Trim của ${holds[idxA].holdName} và ${holds[idxB].holdName} bằng nhau. Không thể giải duy nhất."
                    )
                }

                val wA = (remainingTrimChangeM - remainingWeight * t[idxB]) / denom
                val wB = remainingWeight - wA
                weights[idxA] = wA
                weights[idxB] = wB
            }

            ThreeHoldConstraintType.RATIO_TWO_HOLDS -> {
                val idxA = input.ratioHoldAIndex.coerceIn(0, 2)
                val idxB = input.ratioHoldBIndex.coerceIn(0, 2)
                if (idxA == idxB || (input.ratioA + input.ratioB) <= 0.0) {
                    return ThreeHoldResult(
                        isValid = false,
                        errorMessage = "Hai hầm lập tỷ lệ phải khác nhau và tổng tỷ lệ > 0."
                    )
                }
                val idxC = (0..2).first { it != idxA && it != idxB }
                // Let W_AB = W_A + W_B, where W_A = alpha * W_AB, W_B = (1 - alpha) * W_AB
                val alpha = input.ratioA / (input.ratioA + input.ratioB)
                val tAB = alpha * t[idxA] + (1.0 - alpha) * t[idxB]

                val denom = tAB - t[idxC]
                if (abs(denom) < 1e-9) {
                    return ThreeHoldResult(
                        isValid = false,
                        errorMessage = "Tổ hợp hệ số Trim của 2 hầm tỷ lệ trùng với hầm còn lại. Không thể giải."
                    )
                }

                val wAB = (requiredTrimChangeM - input.totalCargoWeight * t[idxC]) / denom
                val wC = input.totalCargoWeight - wAB
                weights[idxA] = alpha * wAB
                weights[idxB] = (1.0 - alpha) * wAB
                weights[idxC] = wC
            }

            ThreeHoldConstraintType.TARGET_FINAL_FWD_OR_AFT_DRAFT -> {
                // Fallback to equal split on middle hold if needed, or balanced minimal deviation
                // Default to middle hold = W / 3
                val wFixed = input.totalCargoWeight / 3.0
                weights[1] = wFixed
                val remainingWeight = input.totalCargoWeight - wFixed
                val remainingTrimChangeM = requiredTrimChangeM - wFixed * t[1]
                val denom = t[0] - t[2]
                if (abs(denom) < 1e-9) {
                    return ThreeHoldResult(isValid = false, errorMessage = "Hệ số Trim Hầm 1 và Hầm 3 trùng nhau.")
                }
                weights[0] = (remainingTrimChangeM - remainingWeight * t[2]) / denom
                weights[2] = remainingWeight - weights[0]
            }
        }

        val allocations = (0..2).map { i ->
            val w = weights[i]
            val dFwd = w * f[i]
            val dAft = w * a[i]
            val dTrim = dAft - dFwd
            HoldAllocationDetail(
                holdName = holds[i].holdName,
                weightMt = w,
                percentage = (w / input.totalCargoWeight) * 100.0,
                deltaDraftFwdM = dFwd,
                deltaDraftAftM = dAft,
                deltaTrimM = dTrim
            )
        }

        val totalDeltaFwdM = allocations.sumOf { it.deltaDraftFwdM }
        val totalDeltaAftM = allocations.sumOf { it.deltaDraftAftM }
        val finalDraftFwdM = input.initialDraftFwd + totalDeltaFwdM
        val finalDraftAftM = input.initialDraftAft + totalDeltaAftM
        val finalMeanDraftM = (finalDraftFwdM + finalDraftAftM) / 2.0
        val finalTrimM = finalDraftAftM - finalDraftFwdM

        val negativeHolds = allocations.filter { it.weightMt < -1e-3 }
        val warning = if (negativeHolds.isNotEmpty()) {
            "Cảnh báo: ${negativeHolds.joinToString { it.holdName }} có khối lượng âm (${negativeHolds.joinToString { String.format("%.1f MT", it.weightMt) }}). Hãy điều chỉnh lại lượng hàng hầm cố định hoặc tỷ lệ phân bổ để cả 3 hầm đều >= 0 MT."
        } else null

        return ThreeHoldResult(
            isValid = true,
            initialTrimM = initialTrimM,
            targetFinalTrimM = targetFinalTrimM,
            requiredTrimChangeM = requiredTrimChangeM,
            requiredTrimChangeCm = requiredTrimChangeCm,
            allocations = allocations,
            totalDeltaFwdM = totalDeltaFwdM,
            totalDeltaAftM = totalDeltaAftM,
            finalDraftFwdM = finalDraftFwdM,
            finalDraftAftM = finalDraftAftM,
            finalMeanDraftM = finalMeanDraftM,
            finalTrimM = finalTrimM,
            warningMessage = warning
        )
    }
}
