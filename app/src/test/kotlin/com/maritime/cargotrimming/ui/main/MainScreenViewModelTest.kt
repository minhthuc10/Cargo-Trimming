package com.maritime.cargotrimming.ui.main

import com.maritime.cargotrimming.data.CargoTrimmingCalculator
import com.maritime.cargotrimming.data.HoldTrimTableEntry
import com.maritime.cargotrimming.data.LcgReferenceMode
import com.maritime.cargotrimming.data.ThreeHoldConstraintType
import com.maritime.cargotrimming.data.ThreeHoldInput
import com.maritime.cargotrimming.data.TrimDirection
import com.maritime.cargotrimming.data.TwoHoldInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MainScreenViewModelTest {

    @Test
    fun twoHoldTrimming_calculatesCorrectWeightsAndLcg() {
        // Total W = 2500 MT, MTC = 350 t.m/cm, LCF = 92.5 m (from AP)
        // Actual Trim = 0.60 m by Stern (+), Required Trim = 1.20 m by Stern (+)
        // Delta Trim = +0.60 m = +60 cm -> Trimming Moment = 60 * 350 = +21,000 t.m (Aft)
        // Required Arm aft of LCF = 21,000 / 2,500 = +8.40 m -> Required LCG = 92.5 - 8.4 = 84.10 m
        // Hold 1 LCG = 145.0 m, Hold 2 LCG = 38.0 m
        // W1 = 2500 * (84.10 - 38.0) / (145.0 - 38.0) = 2500 * 46.1 / 107.0 = 1077.1028 MT
        // W2 = 2500 - 1077.1028 = 1422.8972 MT
        val input = TwoHoldInput(
            totalCargoWeight = 2500.0,
            mtc = 350.0,
            tpc = 50.0,
            lcf = 92.5,
            lbp = 190.0,
            initialDraftFwd = 10.20,
            initialDraftAft = 10.80,
            actualTrimValue = 0.60,
            actualTrimDir = TrimDirection.BY_STERN,
            requiredTrimValue = 1.20,
            requiredTrimDir = TrimDirection.BY_STERN,
            hold1Name = "Hold 1",
            hold1Lcg = 145.0,
            hold2Name = "Hold 5",
            hold2Lcg = 38.0,
            referenceMode = LcgReferenceMode.AP_OR_MIDSHIP
        )
        val result = CargoTrimmingCalculator.calculateTwoHold(input)

        assertTrue(result.isValid)
        assertEquals(60.0, result.requiredTrimChangeCm, 1e-4)
        assertEquals(21000.0, result.requiredTrimmingMomentTm, 1e-4)
        assertEquals(84.10, result.requiredCargoLcg, 1e-4)
        assertEquals(1077.1028, result.weightHold1, 1e-2)
        assertEquals(1422.8972, result.weightHold2, 1e-2)
        assertEquals(2500.0, result.weightHold1 + result.weightHold2, 1e-4)
    }

    @Test
    fun threeHoldTrimming_fixedMiddleHold_reachesTargetTrimAndTotalWeight() {
        val input = ThreeHoldInput(
            totalCargoWeight = 3200.0,
            tableUnitWeight = 100.0,
            initialDraftFwd = 9.85,
            initialDraftAft = 10.35, // Initial trim = +0.50 m
            requiredTrimValue = 1.10,
            requiredTrimDir = TrimDirection.BY_STERN, // Target trim = +1.10 m -> Delta Trim = +0.60 m
            hold1 = HoldTrimTableEntry("Hold 1", deltaFwdPerUnitM = 0.064, deltaAftPerUnitM = -0.022),
            hold2 = HoldTrimTableEntry("Hold 3", deltaFwdPerUnitM = 0.023, deltaAftPerUnitM = 0.019),
            hold3 = HoldTrimTableEntry("Hold 5", deltaFwdPerUnitM = -0.018, deltaAftPerUnitM = 0.060),
            constraintType = ThreeHoldConstraintType.FIXED_ONE_HOLD,
            fixedHoldIndex = 1,
            fixedHoldWeight = 1000.0
        )

        val result = CargoTrimmingCalculator.calculateThreeHold(input)

        assertTrue(result.isValid)
        assertEquals(3, result.allocations.size)
        val sumWeights = result.allocations.sumOf { it.weightMt }
        assertEquals(3200.0, sumWeights, 1e-4)
        assertEquals(1000.0, result.allocations[1].weightMt, 1e-4)
        assertEquals(1.10, result.finalTrimM, 1e-4)
    }
}
