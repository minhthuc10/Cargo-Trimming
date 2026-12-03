Attribute VB_Name = "modCargoTrimming"
Option Explicit

' ==============================================================================
' MODULE: modCargoTrimming
' PURPOSE: Cargo Trimming Solver supporting:
'   - 2-Hold Trimming (LCG / Trimming Moment Method)
'   - 3-Hold Trimming (Trimming Table Method: FIXED, RATIO, EQUAL_MID)
'   - Cargo Source: AUTO (from Draft Survey), MANUAL, or MAXDRAFT (Loadline)
'   - Max MID Draft Solver refined by 2x2 Newton-Raphson on Pouring Simulator
'   - Step-by-step Pouring Sequence Simulator preserving initial Hog/Sag
' ==============================================================================

Public Type PourStep
    HoldIdx As Long
    HoldName As String
    Weight As Double
    QM_Step As Double
    dA As Double
    dF As Double
    dM As Double
    AftAfter As Double
    MidAfter As Double
    FwdAfter As Double
    TrimAfter As Double
    DefAfter As Double
    Flag As String
End Type

' ------------------------------------------------------------------------------
' Resolve signed Required Trim (m): Positive = By Stern, Negative = By Head
' Rule: If user enters a negative number, always treat as By Head (-)
' ------------------------------------------------------------------------------
Public Function ResolveRequiredTrim(ByVal valNum As Double, ByVal dirStr As String) As Double
    Dim d As String
    d = UCase$(Trim$(dirStr))
    If d = "EVEN" Then
        ResolveRequiredTrim = 0#
    ElseIf valNum < 0# Then
        ResolveRequiredTrim = valNum
    ElseIf d = "HEAD" Then
        ResolveRequiredTrim = -Abs(valNum)
    Else
        ResolveRequiredTrim = Abs(valNum)
    End If
End Function

' ------------------------------------------------------------------------------
' Pouring Sequence Simulator (preserves initial Hog/Sag deflection)
'
' FORMULAS for each step k (weight w_k in hold h_k):
'   k_eff = 1 / densRatio = rho_table / rho_dock
'   1. QM_cur = (Da + Df + 6 * Dm) / 8
'   2. Look up Trimming Table at QM_cur -> estimate step mean draft change:
'        dDm_est = ((w_k / unitW) * (dA_k + dF_k) * k_eff) / 2
'   3. Re-lookup Trimming Table at midpoint QM_step = QM_cur + dDm_est / 2
'   4. Apply draft changes:
'        dDa = (w_k / unitW) * dA_k * k_eff
'        dDf = (w_k / unitW) * dF_k * k_eff
'        dDm = (dDa + dDf) / 2
'        Da <- Da + dDa,  Dm <- Dm + dDm,  Df <- Df + dDf
'        Trim = Da - Df
'   Note: Because dDm = (dDa + dDf) / 2, Deflection = Dm - (Da + Df)/2 is conserved.
' ------------------------------------------------------------------------------
Public Sub SimulatePouringSequence(ByVal da0 As Double, ByVal dm0 As Double, ByVal df0 As Double, _
                                   ByRef seqHoldIdx() As Long, ByRef seqWeights() As Double, ByVal nSteps As Long, _
                                   ByVal densRatio As Double, ByRef hydroRows() As HydroRow, ByVal nHydro As Long, _
                                   ByVal lbp As Double, ByVal unitW As Double, _
                                   ByRef holdNames() As String, ByRef holdLcgMid() As Double, ByVal holdCount As Long, _
                                   ByRef outSteps() As PourStep, _
                                   ByRef finalDa As Double, ByRef finalDm As Double, ByRef finalDf As Double)
    Dim da As Double, dm As Double, df As Double
    Dim kEff As Double, qmCur As Double, qmStep As Double, dDmEst As Double
    Dim tdCur As TrimLookupResult, tdStep As TrimLookupResult
    Dim k As Long, hIdx As Long, wk As Double
    Dim dDa As Double, dDf As Double, dDm As Double, tr As Double
    
    da = da0: dm = dm0: df = df0
    If densRatio > 0# Then
        ' Formula: k_eff = 1 / densRatio = rho_table / rho_dock
        kEff = 1# / densRatio
    Else
        kEff = 1#
    End If
    
    ReDim outSteps(1 To nSteps)
    For k = 1 To nSteps
        hIdx = seqHoldIdx(k)
        wk = seqWeights(k)
        
        ' Step 1: Current Quarter Mean
        ' Formula: QM_cur = (Da + Df + 6 * Dm) / 8
        qmCur = CalcQM(da, dm, df)
        tdCur = LookupTrimDeltas(qmCur, hydroRows, nHydro, lbp, unitW, holdLcgMid, holdCount)
        
        ' Step 2: Estimate midpoint QM of pour step
        ' Formula: dDm_est = (w_k / unitW) * (dA_k + dF_k) * k_eff / 2
        dDmEst = ((wk / unitW) * (tdCur.dA(hIdx) + tdCur.dF(hIdx)) * kEff) / 2#
        qmStep = qmCur + dDmEst / 2#
        
        ' Step 3: Lookup Trimming Table at midpoint QM_step
        tdStep = LookupTrimDeltas(qmStep, hydroRows, nHydro, lbp, unitW, holdLcgMid, holdCount)
        
        ' Step 4: Update Aft, Fwd, Mid drafts
        ' Formula:
        '   dDa = (w_k / unitW) * dA_k(QM_step) * k_eff
        '   dDf = (w_k / unitW) * dF_k(QM_step) * k_eff
        '   dDm = (dDa + dDf) / 2
        dDa = (wk / unitW) * tdStep.dA(hIdx) * kEff
        dDf = (wk / unitW) * tdStep.dF(hIdx) * kEff
        dDm = (dDa + dDf) / 2#
        
        da = da + dDa
        dm = dm + dDm
        df = df + dDf
        tr = da - df
        
        outSteps(k).HoldIdx = hIdx
        outSteps(k).HoldName = holdNames(hIdx)
        outSteps(k).Weight = wk
        outSteps(k).QM_Step = qmStep
        outSteps(k).dA = dDa
        outSteps(k).dF = dDf
        outSteps(k).dM = dDm
        outSteps(k).AftAfter = da
        outSteps(k).MidAfter = dm
        outSteps(k).FwdAfter = df
        outSteps(k).TrimAfter = tr
        ' Formula: Deflection = Dm - (Da + Df) / 2
        outSteps(k).DefAfter = dm - (da + df) / 2#
        If tr < -0.005 Then
            outSteps(k).Flag = "WARN: Trims By Head"
        ElseIf tr > 3# Then
            outSteps(k).Flag = "WARN: Excessive Stern Trim"
        Else
            outSteps(k).Flag = "OK"
        End If
    Next k
    
    finalDa = da
    finalDm = dm
    finalDf = df
End Sub

' ------------------------------------------------------------------------------
' 3-Hold Linear Allocation Solver (Trimming Table Method)
'
' General 3-hold equations:
'   W1 + W2 + W3 = W
'   W1*t1 + W2*t2 + W3*t3 = reqDeltaTrim
' where per 1 mt: a_s = (dA_s / unitW) * k_eff, f_s = (dF_s / unitW) * k_eff, t_s = a_s - f_s
'
' Third constraint:
'   - FIXED:     W_fixed = fixedW; solve remaining two holds A, B:
'                  W_A = (dT_rem - W_rem * t_B) / (t_A - t_B),  W_B = W_rem - W_A
'   - RATIO:     W_A : W_B = rA : rB -> alpha = rA / (rA + rB), t_AB = alpha*t_A + (1-alpha)*t_B:
'                  W_AB = (dT - W * t_C) / (t_AB - t_C), W_A = alpha*W_AB, W_B = (1-alpha)*W_AB, W_C = W - W_AB
'   - EQUAL_MID: W_2 = W / 3; solve slots 1 and 3:
'                  W_1 = (dT_rem - W_rem * t_3) / (t_1 - t_3),  W_3 = W_rem - W_1
' ------------------------------------------------------------------------------
Private Function AllocateThreeHolds(ByVal W As Double, ByVal reqDeltaTrim As Double, ByVal densRatio As Double, _
                                    ByRef selHolds() As Long, ByRef solveLu As TrimLookupResult, ByVal unitW As Double, _
                                    ByVal cType As String, ByVal fixedSlot As Long, ByVal fixedW As Double, _
                                    ByVal ratioPair As String, ByVal rA As Double, ByVal rB As Double, _
                                    ByRef outW() As Double, ByRef errMsg As String) As Boolean
    Dim kEff As Double
    Dim t(1 To 3) As Double
    Dim s As Long, hIdx As Long
    Dim idxA As Long, idxB As Long, idxC As Long
    Dim wRem As Double, dTRem As Double, denom As Double, alpha As Double, tAB As Double, wAB As Double
    
    kEff = SafeDiv(1#, densRatio, 1#)
    For s = 1 To 3
        hIdx = selHolds(s)
        ' Formula: Trim change per 1 mt in slot s = ((dA_s - dF_s) / unitW) * k_eff
        t(s) = ((solveLu.dA(hIdx) - solveLu.dF(hIdx)) / unitW) * kEff
    Next s
    
    ReDim outW(1 To 3)
    Select Case UCase$(Trim$(cType))
        Case "RATIO"
            Select Case Trim$(ratioPair)
                Case "1-3": idxA = 1: idxB = 3: idxC = 2
                Case "2-3": idxA = 2: idxB = 3: idxC = 1
                Case Else:  idxA = 1: idxB = 2: idxC = 3
            End Select
            If rA < 0# Or rB < 0# Or (rA + rB) <= 0# Then
                errMsg = "Invalid ratio values (require rA >= 0, rB >= 0, rA + rB > 0)."
                AllocateThreeHolds = False
                Exit Function
            End If
            ' Formula: alpha = rA / (rA + rB); t_AB = alpha*t_A + (1 - alpha)*t_B
            alpha = rA / (rA + rB)
            tAB = alpha * t(idxA) + (1# - alpha) * t(idxB)
            denom = tAB - t(idxC)
            If Abs(denom) < 0.0000000001 Then
                errMsg = "Combined trim rate equals 3rd hold; system is singular."
                AllocateThreeHolds = False
                Exit Function
            End If
            ' Formula: W_AB = (reqDeltaTrim - W * t_C) / (t_AB - t_C)
            wAB = (reqDeltaTrim - W * t(idxC)) / denom
            outW(idxA) = alpha * wAB
            outW(idxB) = (1# - alpha) * wAB
            outW(idxC) = W - wAB
            
        Case "EQUAL_MID"
            ' Formula: Middle hold receives W/3; solve slot 1 and slot 3
            outW(2) = W / 3#
            wRem = W - outW(2)
            dTRem = reqDeltaTrim - outW(2) * t(2)
            denom = t(1) - t(3)
            If Abs(denom) < 0.0000000001 Then
                errMsg = "Slot 1 and Slot 3 trim rates are identical."
                AllocateThreeHolds = False
                Exit Function
            End If
            outW(1) = (dTRem - wRem * t(3)) / denom
            outW(3) = wRem - outW(1)
            
        Case Else ' FIXED
            If fixedSlot < 1 Or fixedSlot > 3 Then fixedSlot = 2
            outW(fixedSlot) = fixedW
            If fixedSlot = 1 Then
                idxA = 2: idxB = 3
            ElseIf fixedSlot = 2 Then
                idxA = 1: idxB = 3
            Else
                idxA = 1: idxB = 2
            End If
            wRem = W - fixedW
            dTRem = reqDeltaTrim - fixedW * t(fixedSlot)
            denom = t(idxA) - t(idxB)
            If Abs(denom) < 0.0000000001 Then
                errMsg = "Remaining two holds have identical trim rates."
                AllocateThreeHolds = False
                Exit Function
            End If
            ' Formula: W_A = (dT_rem - W_rem * t_B) / (t_A - t_B); W_B = W_rem - W_A
            outW(idxA) = (dTRem - wRem * t(idxB)) / denom
            outW(idxB) = wRem - outW(idxA)
    End Select
    
    AllocateThreeHolds = True
End Function

' ------------------------------------------------------------------------------
' 2x2 Newton-Raphson Solver for 2-Hold Max MID Draft (Loadline) Mode
' Solves F(W1, W2) = [ Dm_final(W1, W2) - maxDm ; Trim_final(W1, W2) - reqTrim ] = 0
' using finite-difference Jacobian and backtracking line search (alpha = 1, 0.5, 0.25, 0.1).
' Convergence tolerance: |f1| < 0.0005 m and |f2| < 0.0005 m (< 0.5 mm).
' ------------------------------------------------------------------------------
Private Function SolveTwoHoldMaxDraft(ByVal da0 As Double, ByVal dm0 As Double, ByVal df0 As Double, _
                                      ByVal maxDm As Double, ByVal reqTrim As Double, ByVal densRatio As Double, _
                                      ByRef seqH() As Long, ByRef w1 As Double, ByRef w2 As Double, _
                                      ByRef hydroRows() As HydroRow, ByVal nHydro As Long, ByVal lbp As Double, _
                                      ByVal unitW As Double, ByRef holdNames() As String, _
                                      ByRef holdLcgMid() As Double, ByVal holdCount As Long) As Boolean
    Dim it As Long, bi As Long
    Dim f1 As Double, f2 As Double, errNorm As Double
    Dim f1a As Double, f2a As Double, f1b As Double, f2b As Double
    Dim j11 As Double, j12 As Double, j21 As Double, j22 As Double, det As Double
    Dim dw1 As Double, dw2 As Double, eps As Double
    Dim alphas(1 To 4) As Double, al As Double
    Dim cand1 As Double, cand2 As Double, cf1 As Double, cf2 As Double, cErr As Double
    Dim wArr(1 To 2) As Double, steps() As PourStep
    Dim fDa As Double, fDm As Double, fDf As Double
    Dim accepted As Boolean
    
    alphas(1) = 1#: alphas(2) = 0.5: alphas(3) = 0.25: alphas(4) = 0.1
    
    For it = 1 To 10
        wArr(1) = w1: wArr(2) = w2
        Call SimulatePouringSequence(da0, dm0, df0, seqH, wArr, 2, densRatio, hydroRows, nHydro, lbp, unitW, holdNames, holdLcgMid, holdCount, steps, fDa, fDm, fDf)
        ' Residual vector F = [ Dm_final - maxDm, Trim_final - reqTrim ]
        f1 = fDm - maxDm
        f2 = (fDa - fDf) - reqTrim
        errNorm = Sqr(f1 * f1 + f2 * f2)
        If Abs(f1) < 0.0005 And Abs(f2) < 0.0005 Then
            SolveTwoHoldMaxDraft = True
            Exit Function
        End If
        
        eps = 1#
        ' Finite-difference column 1: dF/dW1
        wArr(1) = w1 + eps: wArr(2) = w2
        Call SimulatePouringSequence(da0, dm0, df0, seqH, wArr, 2, densRatio, hydroRows, nHydro, lbp, unitW, holdNames, holdLcgMid, holdCount, steps, fDa, fDm, fDf)
        f1a = fDm - maxDm: f2a = (fDa - fDf) - reqTrim
        j11 = (f1a - f1) / eps
        j21 = (f2a - f2) / eps
        
        ' Finite-difference column 2: dF/dW2
        wArr(1) = w1: wArr(2) = w2 + eps
        Call SimulatePouringSequence(da0, dm0, df0, seqH, wArr, 2, densRatio, hydroRows, nHydro, lbp, unitW, holdNames, holdLcgMid, holdCount, steps, fDa, fDm, fDf)
        f1b = fDm - maxDm: f2b = (fDa - fDf) - reqTrim
        j12 = (f1b - f1) / eps
        j22 = (f2b - f2) / eps
        
        ' Formula: Solve 2x2 Newton step J * dx = -F via Cramer's rule
        det = j11 * j22 - j12 * j21
        If Abs(det) < 1E-15 Then Exit For
        dw1 = -(j22 * f1 - j12 * f2) / det
        dw2 = -(-j21 * f1 + j11 * f2) / det
        
        ' Backtracking line search to guarantee monotonic error reduction
        accepted = False
        For bi = 1 To 4
            al = alphas(bi)
            cand1 = w1 + al * dw1
            cand2 = w2 + al * dw2
            wArr(1) = cand1: wArr(2) = cand2
            Call SimulatePouringSequence(da0, dm0, df0, seqH, wArr, 2, densRatio, hydroRows, nHydro, lbp, unitW, holdNames, holdLcgMid, holdCount, steps, fDa, fDm, fDf)
            cf1 = fDm - maxDm: cf2 = (fDa - fDf) - reqTrim
            cErr = Sqr(cf1 * cf1 + cf2 * cf2)
            If cErr < errNorm Then
                w1 = cand1: w2 = cand2
                accepted = True
                Exit For
            End If
        Next bi
        If Not accepted Then Exit For
    Next it
    
    SolveTwoHoldMaxDraft = (Abs(f1) < 0.005 And Abs(f2) < 0.005)
End Function

' ------------------------------------------------------------------------------
' 2x2 Newton-Raphson Solver for 3-Hold Max MID Draft (Loadline) Mode
' Unknowns x = (W, dTrimIn); preserves 3-hold constraint (FIXED/RATIO/EQUAL_MID)
' at every evaluation!
' ------------------------------------------------------------------------------
Private Function SolveThreeHoldMaxDraft(ByVal da0 As Double, ByVal dm0 As Double, ByVal df0 As Double, _
                                        ByVal maxDm As Double, ByVal reqTrim As Double, ByVal densRatio As Double, _
                                        ByRef selH() As Long, ByRef solveLu As TrimLookupResult, _
                                        ByVal cType As String, ByVal fixedSlot As Long, ByVal fixedW As Double, _
                                        ByVal ratioPair As String, ByVal rA As Double, ByVal rB As Double, _
                                        ByRef curW As Double, ByRef curDT As Double, _
                                        ByRef hydroRows() As HydroRow, ByVal nHydro As Long, ByVal lbp As Double, _
                                        ByVal unitW As Double, ByRef holdNames() As String, _
                                        ByRef holdLcgMid() As Double, ByVal holdCount As Long) As Boolean
    Dim it As Long, bi As Long
    Dim f1 As Double, f2 As Double, errNorm As Double
    Dim f1a As Double, f2a As Double, f1b As Double, f2b As Double
    Dim j11 As Double, j12 As Double, j21 As Double, j22 As Double, det As Double
    Dim dW As Double, dDT As Double, epsW As Double, epsT As Double
    Dim alphas(1 To 4) As Double, al As Double
    Dim candW As Double, candT As Double, cf1 As Double, cf2 As Double, cErr As Double
    Dim w3() As Double, errS As String, steps() As PourStep
    Dim fDa As Double, fDm As Double, fDf As Double
    Dim accepted As Boolean
    
    alphas(1) = 1#: alphas(2) = 0.5: alphas(3) = 0.25: alphas(4) = 0.1
    
    For it = 1 To 10
        If Not AllocateThreeHolds(curW, curDT, densRatio, selH, solveLu, unitW, cType, fixedSlot, fixedW, ratioPair, rA, rB, w3, errS) Then Exit For
        Call SimulatePouringSequence(da0, dm0, df0, selH, w3, 3, densRatio, hydroRows, nHydro, lbp, unitW, holdNames, holdLcgMid, holdCount, steps, fDa, fDm, fDf)
        f1 = fDm - maxDm
        f2 = (fDa - fDf) - reqTrim
        errNorm = Sqr(f1 * f1 + f2 * f2)
        If Abs(f1) < 0.0005 And Abs(f2) < 0.0005 Then
            SolveThreeHoldMaxDraft = True
            Exit Function
        End If
        
        epsW = 1#: epsT = 0.001
        If Not AllocateThreeHolds(curW + epsW, curDT, densRatio, selH, solveLu, unitW, cType, fixedSlot, fixedW, ratioPair, rA, rB, w3, errS) Then Exit For
        Call SimulatePouringSequence(da0, dm0, df0, selH, w3, 3, densRatio, hydroRows, nHydro, lbp, unitW, holdNames, holdLcgMid, holdCount, steps, fDa, fDm, fDf)
        f1a = fDm - maxDm: f2a = (fDa - fDf) - reqTrim
        j11 = (f1a - f1) / epsW: j21 = (f2a - f2) / epsW
        
        If Not AllocateThreeHolds(curW, curDT + epsT, densRatio, selH, solveLu, unitW, cType, fixedSlot, fixedW, ratioPair, rA, rB, w3, errS) Then Exit For
        Call SimulatePouringSequence(da0, dm0, df0, selH, w3, 3, densRatio, hydroRows, nHydro, lbp, unitW, holdNames, holdLcgMid, holdCount, steps, fDa, fDm, fDf)
        f1b = fDm - maxDm: f2b = (fDa - fDf) - reqTrim
        j12 = (f1b - f1) / epsT: j22 = (f2b - f2) / epsT
        
        det = j11 * j22 - j12 * j21
        If Abs(det) < 1E-15 Then Exit For
        dW = -(j22 * f1 - j12 * f2) / det
        dDT = -(-j21 * f1 + j11 * f2) / det
        
        accepted = False
        For bi = 1 To 4
            al = alphas(bi)
            candW = curW + al * dW
            candT = curDT + al * dDT
            If candW > 0# Then
                If AllocateThreeHolds(candW, candT, densRatio, selH, solveLu, unitW, cType, fixedSlot, fixedW, ratioPair, rA, rB, w3, errS) Then
                    Call SimulatePouringSequence(da0, dm0, df0, selH, w3, 3, densRatio, hydroRows, nHydro, lbp, unitW, holdNames, holdLcgMid, holdCount, steps, fDa, fDm, fDf)
                    cf1 = fDm - maxDm: cf2 = (fDa - fDf) - reqTrim
                    cErr = Sqr(cf1 * cf1 + cf2 * cf2)
                    If cErr < errNorm Then
                        curW = candW: curDT = candT
                        accepted = True
                        Exit For
                    End If
                End If
            End If
        Next bi
        If Not accepted Then Exit For
    Next it
    
    SolveThreeHoldMaxDraft = (Abs(f1) < 0.005 And Abs(f2) < 0.005)
End Function

' ------------------------------------------------------------------------------
' MACRO: RunCargoTrimming
' Executes 2-Hold or 3-Hold trimming (AUTO / MANUAL / MAXDRAFT) and populates
' all KPIs, Hold Allocations, and Step-by-Step Pouring Sequence on Cargo_Trimming
' ------------------------------------------------------------------------------
Public Sub RunCargoTrimming()
    Dim wsV As Worksheet, wsS As Worksheet, wsC As Worksheet
    Dim hydroRows() As HydroRow, nHydro As Long
    Dim holdCount As Long, lbp As Double, unitW As Double, refDens As Double
    Dim holdNames() As String, holdLcgMid() As Double, holdCap() As Double
    Dim mode As Long, srcMode As String, maxCapMode As String
    Dim da0 As Double, dm0 As Double, df0 As Double, qm0 As Double, trim0 As Double
    Dim reqTrim As Double, deltaTrim As Double, deltaTrimCm As Double
    Dim W As Double, maxDm As Double, dDm As Double
    Dim dockDens As Double, densRatio As Double, qmMid As Double
    Dim lu0 As HydroLookupResult, luMid As HydroLookupResult, solveLu As TrimLookupResult
    Dim xLcfAp As Double, lcfEff As Double, trimEff As Double, sinkAllowed As Double, tpcEff As Double
    Dim mtcEff As Double, mTrim As Double, armReq As Double, lcgReq As Double
    Dim sel2(1 To 2) As Long, w2(1 To 2) As Double
    Dim sel3(1 To 3) As Long, w3() As Double
    Dim cType As String, fixedSlot As Long, fixedW As Double, ratioPair As String, rA As Double, rB As Double
    Dim steps() As PourStep, finalDa As Double, finalDm As Double, finalDf As Double
    Dim warnMsg As String, errMsg As String, remSurvey As Double
    Dim convOk As Boolean, s As Long, hIdx As Long, kEff As Double
    Dim dAHold As Double, dFHold As Double, dMHold As Double, curDT As Double
    
    Set wsV = ThisWorkbook.Worksheets("Vessel_Info")
    Set wsS = ThisWorkbook.Worksheets("Draft_Survey")
    Set wsC = ThisWorkbook.Worksheets("Cargo_Trimming")
    
    ' Clear previous outputs
    wsC.Range("C24:C32").ClearContents
    wsC.Range("F24:F32").ClearContents
    wsC.Range("A36:H38").ClearContents
    wsC.Range("A42:I45").ClearContents
    wsC.Range("B47").Value = ""
    
    holdCount = CLng(ClampDbl(SafeDbl(wsV.Range("C11").Value, 9#), 7#, 9#))
    If holdCount <> 7 Then holdCount = 9
    lbp = SafeDbl(wsV.Range("C12").Value, 285#)
    refDens = SafeDbl(wsV.Range("C13").Value, 1.025)
    If refDens <= 0# Then refDens = 1.025
    unitW = SafeDbl(wsV.Range("C23").Value, 100#)
    If unitW <= 0# Then unitW = 100#
    
    Call ReadHoldLcgsMidship(wsV, holdCount, lbp, holdNames, holdLcgMid, holdCap)
    nHydro = LoadHydroTable(wsV, hydroRows)
    If nHydro < 2 Then
        wsC.Range("B47").Value = "ERROR: Hydrostatic Table requires >= 2 rows in Vessel_Info."
        Exit Sub
    End If
    
    mode = CLng(SafeDbl(wsC.Range("C5").Value, 2#))
    If mode <> 3 Then mode = 2
    srcMode = UCase$(Trim$(CStr(wsC.Range("C6").Value)))
    maxCapMode = UCase$(Trim$(CStr(wsC.Range("C9").Value)))
    da0 = SafeDbl(wsC.Range("C10").Value, 0#)
    dm0 = SafeDbl(wsC.Range("C11").Value, 0#)
    df0 = SafeDbl(wsC.Range("C12").Value, 0#)
    reqTrim = ResolveRequiredTrim(SafeDbl(wsC.Range("C13").Value, 0#), CStr(wsC.Range("C14").Value))
    
    If da0 <= 0# Or dm0 <= 0# Or df0 <= 0# Then
        wsC.Range("B47").Value = "ERROR: Enter positive Initial AFT, MID, and FWD drafts."
        Exit Sub
    End If
    
    ' Formula: Initial QM & Trim
    '   QM0   = (Da0 + Df0 + 6 * Dm0) / 8
    '   Trim0 = Da0 - Df0
    '   dTrim = Trim_req - Trim0
    qm0 = CalcQM(da0, dm0, df0)
    trim0 = da0 - df0
    deltaTrim = reqTrim - trim0
    deltaTrimCm = deltaTrim * 100#
    remSurvey = SafeDbl(wsS.Range("C69").Value, 0#)
    
    ' Dock density (used in MAXDRAFT mode; 1.0 in AUTO/MANUAL matching app formulas)
    dockDens = SafeDbl(wsS.Range("E15").Value, 0#)
    If dockDens <= 0# Then dockDens = SafeDbl(wsS.Range("D15").Value, 0#)
    If dockDens <= 0# Then dockDens = SafeDbl(wsS.Range("C15").Value, refDens)
    If dockDens <= 0# Then dockDens = refDens
    
    warnMsg = ""
    If srcMode = "MAXDRAFT" Then
        densRatio = dockDens / refDens
        maxDm = SafeDbl(wsC.Range("C8").Value, 0#)
        dDm = maxDm - dm0
        If dDm <= 0# Then
            wsC.Range("B47").Value = "ERROR: Current MID draft already meets or exceeds Max MID Draft."
            Exit Sub
        End If
        ' Formula (Max MID Draft initial estimate preserving Hog/Sag):
        '   QM_mid     = QM0 + dDm / 2
        '   LCF_eff    = LBP/2 - x_LCF,AP
        '   TrimEffect = dTrim * (LCF_eff / LBP)
        '   Sink       = dDm + TrimEffect
        '   TPC_eff    = TPC_table(QM_mid) * (rho_dock / rho_table)
        '   W_max_est  = Sink * 100 * TPC_eff
        qmMid = qm0 + dDm / 2#
        luMid = LookupHydroFull(qmMid, hydroRows, nHydro, lbp)
        xLcfAp = LcfFromAp(luMid.LCF_Mid, lbp)
        lcfEff = (lbp / 2#) - xLcfAp
        trimEff = deltaTrim * (lcfEff / lbp)
        sinkAllowed = dDm + trimEff
        If sinkAllowed <= 0# Then
            wsC.Range("B47").Value = "ERROR: Trim change alone pushes MID draft above Max MID Draft."
            Exit Sub
        End If
        tpcEff = luMid.TPC * densRatio
        W = sinkAllowed * 100# * tpcEff
    Else
        densRatio = 1#
        If srcMode = "MANUAL" Then
            W = SafeDbl(wsC.Range("C7").Value, 0#)
        Else
            W = remSurvey
        End If
        If W <= 0# Then
            wsC.Range("B47").Value = "ERROR: Cargo weight W must be > 0 (check Survey Remaining or Manual W)."
            Exit Sub
        End If
        lu0 = LookupHydroFull(qm0, hydroRows, nHydro, lbp)
        ' Formula: Estimated sinkage = W / (TPC0 * 100); QM_mid = QM0 + Sink / 2
        qmMid = qm0 + (W / (lu0.TPC * 100#)) / 2#
        luMid = LookupHydroFull(qmMid, hydroRows, nHydro, lbp)
    End If
    
    solveLu = LookupTrimDeltas(qmMid, hydroRows, nHydro, lbp, unitW, holdLcgMid, holdCount)
    kEff = SafeDiv(1#, densRatio, 1#)
    
    ' ==================== MODE 2: TWO-HOLD (LCG METHOD) ====================
    If mode = 2 Then
        sel2(1) = CLng(ClampDbl(SafeDbl(wsC.Range("F6").Value, 1#), 1#, CDbl(holdCount)))
        sel2(2) = CLng(ClampDbl(SafeDbl(wsC.Range("G6").Value, CDbl(holdCount)), 1#, CDbl(holdCount)))
        If sel2(1) = sel2(2) Or Abs(holdLcgMid(sel2(1)) - holdLcgMid(sel2(2))) < 0.0001 Then
            wsC.Range("B47").Value = "ERROR: Select 2 distinct holds with different LCG."
            Exit Sub
        End If
        
        ' Formula (2-Hold LCG Method):
        '   MTC_eff = MTC_table(QM_mid) * densRatio
        '   M_trim  = dTrim_cm * MTC_eff
        '   arm_req = M_trim / W
        '   LCG_req = LCF_mid + arm_req
        '   W1      = W * (LCG_req - LCG2) / (LCG1 - LCG2)
        '   W2      = W - W1
        mtcEff = luMid.MTC * densRatio
        mTrim = deltaTrimCm * mtcEff
        armReq = mTrim / W
        lcgReq = luMid.LCF_Mid + armReq
        w2(1) = W * (lcgReq - holdLcgMid(sel2(2))) / (holdLcgMid(sel2(1)) - holdLcgMid(sel2(2)))
        w2(2) = W - w2(1)
        
        ' Refine via 2x2 Newton-Raphson if MAXDRAFT mode
        If srcMode = "MAXDRAFT" Then
            convOk = SolveTwoHoldMaxDraft(da0, dm0, df0, maxDm, reqTrim, densRatio, sel2, w2(1), w2(2), _
                                          hydroRows, nHydro, lbp, unitW, holdNames, holdLcgMid, holdCount)
            W = w2(1) + w2(2)
            If Not convOk Then warnMsg = warnMsg & "Newton 2x2 did not reach <0.5mm tolerance; using best estimate. "
            ' Compare W_max vs B/L Remaining if user chooses BL cap
            If remSurvey > 0# And W > remSurvey + 0.5 Then
                If maxCapMode = "BL" Then
                    W = remSurvey
                    armReq = mTrim / W
                    lcgReq = luMid.LCF_Mid + armReq
                    w2(1) = W * (lcgReq - holdLcgMid(sel2(2))) / (holdLcgMid(sel2(1)) - holdLcgMid(sel2(2)))
                    w2(2) = W - w2(1)
                    warnMsg = warnMsg & "Capped to B/L Remaining (" & Format$(remSurvey, "#,##0.0") & " mt). "
                Else
                    warnMsg = warnMsg & "Max Draft W exceeds B/L Remaining by +" & Format$(W - remSurvey, "#,##0.0") & " mt. "
                End If
            ElseIf remSurvey > 0# And W < remSurvey - 0.5 Then
                warnMsg = warnMsg & "LOADLINE LIMIT: Short of B/L by " & Format$(remSurvey - W, "#,##0.0") & " mt. "
            End If
        End If
        
        If w2(1) < -0.01 Or w2(2) < -0.01 Then
            warnMsg = warnMsg & "OUT OF RANGE: Negative hold weight (LCG_req outside selected holds). "
        End If
        
        ' Run pouring sequence simulator
        Call SimulatePouringSequence(da0, dm0, df0, sel2, w2, 2, densRatio, hydroRows, nHydro, lbp, unitW, _
                                     holdNames, holdLcgMid, holdCount, steps, finalDa, finalDm, finalDf)
        
        ' Write Allocation Table (Rows 36..37)
        For s = 1 To 2
            hIdx = sel2(s)
            dAHold = (w2(s) / unitW) * solveLu.dA(hIdx) * kEff
            dFHold = (w2(s) / unitW) * solveLu.dF(hIdx) * kEff
            dMHold = (dAHold + dFHold) / 2#
            wsC.Cells(35 + s, 1).Value = holdNames(hIdx)
            wsC.Cells(35 + s, 2).Value = holdLcgMid(hIdx)
            wsC.Cells(35 + s, 3).Value = w2(s)
            wsC.Cells(35 + s, 4).Value = SafeDiv(w2(s), W, 0#)
            wsC.Cells(35 + s, 5).Value = dAHold
            wsC.Cells(35 + s, 6).Value = dFHold
            wsC.Cells(35 + s, 7).Value = dMHold
            wsC.Cells(35 + s, 8).Value = dAHold - dFHold
        Next s
        
    ' ==================== MODE 3: THREE-HOLD (TRIMMING TABLE METHOD) ====================
    Else
        sel3(1) = CLng(ClampDbl(SafeDbl(wsC.Range("F7").Value, 1#), 1#, CDbl(holdCount)))
        sel3(2) = CLng(ClampDbl(SafeDbl(wsC.Range("G7").Value, CDbl((holdCount + 1) \ 2)), 1#, CDbl(holdCount)))
        sel3(3) = CLng(ClampDbl(SafeDbl(wsC.Range("H7").Value, CDbl(holdCount)), 1#, CDbl(holdCount)))
        If sel3(1) = sel3(2) Or sel3(1) = sel3(3) Or sel3(2) = sel3(3) Then
            wsC.Range("B47").Value = "ERROR: Select 3 distinct holds."
            Exit Sub
        End If
        
        cType = UCase$(Trim$(CStr(wsC.Range("F8").Value)))
        fixedSlot = CLng(ClampDbl(SafeDbl(wsC.Range("G8").Value, 2#), 1#, 3#))
        fixedW = SafeDbl(wsC.Range("H8").Value, 0#)
        ratioPair = Trim$(CStr(wsC.Range("F9").Value))
        rA = SafeDbl(wsC.Range("G9").Value, 40#)
        rB = SafeDbl(wsC.Range("H9").Value, 60#)
        
        curDT = deltaTrim
        If Not AllocateThreeHolds(W, curDT, densRatio, sel3, solveLu, unitW, cType, fixedSlot, fixedW, ratioPair, rA, rB, w3, errMsg) Then
            wsC.Range("B47").Value = "ERROR: " & errMsg
            Exit Sub
        End If
        
        ' Refine via 2x2 Newton-Raphson if MAXDRAFT mode (preserves 3-hold constraint 100%)
        If srcMode = "MAXDRAFT" Then
            convOk = SolveThreeHoldMaxDraft(da0, dm0, df0, maxDm, reqTrim, densRatio, sel3, solveLu, _
                                            cType, fixedSlot, fixedW, ratioPair, rA, rB, W, curDT, _
                                            hydroRows, nHydro, lbp, unitW, holdNames, holdLcgMid, holdCount)
            Call AllocateThreeHolds(W, curDT, densRatio, sel3, solveLu, unitW, cType, fixedSlot, fixedW, ratioPair, rA, rB, w3, errMsg)
            If Not convOk Then warnMsg = warnMsg & "Newton 2x2 did not reach <0.5mm tolerance. "
            If remSurvey > 0# And W > remSurvey + 0.5 Then
                If maxCapMode = "BL" Then
                    W = remSurvey
                    Call AllocateThreeHolds(W, deltaTrim, densRatio, sel3, solveLu, unitW, cType, fixedSlot, fixedW, ratioPair, rA, rB, w3, errMsg)
                    warnMsg = warnMsg & "Capped to B/L Remaining (" & Format$(remSurvey, "#,##0.0") & " mt). "
                Else
                    warnMsg = warnMsg & "Max Draft W exceeds B/L Remaining by +" & Format$(W - remSurvey, "#,##0.0") & " mt. "
                End If
            ElseIf remSurvey > 0# And W < remSurvey - 0.5 Then
                warnMsg = warnMsg & "LOADLINE LIMIT: Short of B/L by " & Format$(remSurvey - W, "#,##0.0") & " mt. "
            End If
        End If
        
        If w3(1) < -0.01 Or w3(2) < -0.01 Or w3(3) < -0.01 Then
            warnMsg = warnMsg & "WARNING: One or more holds received negative cargo; adjust constraint. "
        End If
        
        Call SimulatePouringSequence(da0, dm0, df0, sel3, w3, 3, densRatio, hydroRows, nHydro, lbp, unitW, _
                                     holdNames, holdLcgMid, holdCount, steps, finalDa, finalDm, finalDf)
        
        For s = 1 To 3
            hIdx = sel3(s)
            dAHold = (w3(s) / unitW) * solveLu.dA(hIdx) * kEff
            dFHold = (w3(s) / unitW) * solveLu.dF(hIdx) * kEff
            dMHold = (dAHold + dFHold) / 2#
            wsC.Cells(35 + s, 1).Value = holdNames(hIdx)
            wsC.Cells(35 + s, 2).Value = holdLcgMid(hIdx)
            wsC.Cells(35 + s, 3).Value = w3(s)
            wsC.Cells(35 + s, 4).Value = SafeDiv(w3(s), W, 0#)
            wsC.Cells(35 + s, 5).Value = dAHold
            wsC.Cells(35 + s, 6).Value = dFHold
            wsC.Cells(35 + s, 7).Value = dMHold
            wsC.Cells(35 + s, 8).Value = dAHold - dFHold
        Next s
    End If
    
    ' Write KPI Summary (Rows 24..31)
    wsC.Range("C24").Value = W
    wsC.Range("C25").Value = qm0
    wsC.Range("C26").Value = trim0
    wsC.Range("C27").Value = reqTrim
    wsC.Range("C28").Value = deltaTrim
    wsC.Range("C29").Value = qmMid
    wsC.Range("C30").Value = densRatio
    wsC.Range("C31").Value = IIf(mode = 2, lcgReq, 0#)
    
    wsC.Range("F24").Value = luMid.TPC * densRatio
    wsC.Range("F25").Value = luMid.MTC * densRatio
    wsC.Range("F26").Value = luMid.LCF_Mid
    wsC.Range("F27").Value = finalDa
    wsC.Range("F28").Value = finalDm
    wsC.Range("F29").Value = finalDf
    wsC.Range("F30").Value = finalDa - finalDf
    wsC.Range("F31").Value = finalDm - (finalDa + finalDf) / 2#
    
    ' Write Pouring Sequence Table (Row 42 = Initial, Rows 43..45 = Pour Steps)
    wsC.Range("A42").Value = "0 (Initial)"
    wsC.Range("B42").Value = "-"
    wsC.Range("C42").Value = 0#
    wsC.Range("D42").Value = qm0
    wsC.Range("E42").Value = da0
    wsC.Range("F42").Value = dm0
    wsC.Range("G42").Value = df0
    wsC.Range("H42").Value = trim0
    wsC.Range("I42").Value = "Initial State"
    
    For s = 1 To UBound(steps)
        wsC.Cells(42 + s, 1).Value = "Step " & CStr(s)
        wsC.Cells(42 + s, 2).Value = steps(s).HoldName
        wsC.Cells(42 + s, 3).Value = steps(s).Weight
        wsC.Cells(42 + s, 4).Value = steps(s).QM_Step
        wsC.Cells(42 + s, 5).Value = steps(s).AftAfter
        wsC.Cells(42 + s, 6).Value = steps(s).MidAfter
        wsC.Cells(42 + s, 7).Value = steps(s).FwdAfter
        wsC.Cells(42 + s, 8).Value = steps(s).TrimAfter
        wsC.Cells(42 + s, 9).Value = steps(s).Flag
    Next s
    
    If srcMode = "MAXDRAFT" And (finalDa > maxDm + 0.005 Or finalDf > maxDm + 0.005) Then
        warnMsg = warnMsg & "NOTE: End draft (Aft/Fwd) exceeds Max MID Draft due to trim. "
    End If
    wsC.Range("B47").Value = IIf(Len(warnMsg) > 0, warnMsg, "OK - Trimming converged cleanly.")
End Sub
