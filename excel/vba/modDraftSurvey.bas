Attribute VB_Name = "modDraftSurvey"
Option Explicit

' ==============================================================================
' MODULE: modDraftSurvey
' PURPOSE: Complete 3-stage Maritime Draft Survey Engine (Initial, Intermediate,
'          Final) using Nemoto 1st & 2nd Trim Corrections and Density Correction.
'          Also populates the 1-page A4 print-ready "Survey_Report" worksheet.
' ==============================================================================

Public Type SurveyStageResult
    Valid As Boolean
    ErrMsg As String
    ' Observed means & apparent trim
    DaObs As Double
    DmObs As Double
    DfObs As Double
    AppTrim As Double
    LBM As Double
    Slope As Double
    ' Perpendicular corrections & true drafts
    CorrA As Double
    CorrM As Double
    CorrF As Double
    Da As Double
    Dm As Double
    Df As Double
    TrueTrim As Double
    ' Means & deflection
    EndMean As Double
    MoM As Double
    QM As Double
    Deflection As Double
    LookupDraft As Double
    ' Hydrostatic values
    Clamped As Boolean
    DispMean As Double
    TPC As Double
    LCF_Mid As Double
    MTC_Mean As Double
    MTC_Minus As Double
    MTC_Plus As Double
    dMdZ As Double
    ' Trim & Density corrections
    FTC As Double
    STC As Double
    TrimCorrDisp As Double
    DockDens As Double
    DensCorr As Double
    CorrDisp As Double
    ' Deductibles & Net Displacement
    TotDeduct As Double
    NetDisp As Double
    DWT As Double
    CargoOnBoard As Double
End Type

' ------------------------------------------------------------------------------
' Compute one Draft Survey stage (colIdx: 3=Initial, 4=Intermediate, 5=Final)
' ------------------------------------------------------------------------------
Public Function ComputeSurveyStage(ByVal wsV As Worksheet, ByVal wsS As Worksheet, _
                                   ByVal colIdx As Long, ByRef hydroRows() As HydroRow, _
                                   ByVal nHydro As Long) As SurveyStageResult
    Dim res As SurveyStageResult
    Dim lbp As Double, refDens As Double, lightship As Double, shipConst As Double, keel As Double
    Dim ap As Double, asb As Double, mp As Double, msb As Double, fp As Double, fsb As Double
    Dim setAft As String, setMid As String, setFwd As String
    Dim dAOff As Double, dMOff As Double, dFOff As Double
    Dim lbmGeom As Double, lbmEntered As Double
    Dim hydroMode As String
    Dim luMid As HydroLookupResult, luM As HydroLookupResult, luP As HydroLookupResult
    Dim bw As Double, fw As Double, hsfo As Double, vlsfo As Double, lsmgo As Double, lo As Double, oth As Double
    
    lbp = SafeDbl(wsV.Range("C12").Value, 0#)
    refDens = SafeDbl(wsV.Range("C13").Value, 1.025)
    If refDens <= 0# Then refDens = 1.025
    lightship = SafeDbl(wsV.Range("C14").Value, 0#)
    shipConst = SafeDbl(wsV.Range("C15").Value, 0#)
    keel = SafeDbl(wsV.Range("C16").Value, 0#)
    If keel < 0# Then keel = 0#
    
    If lbp <= 0# Then
        res.Valid = False
        res.ErrMsg = "LBP must be > 0 in Vessel_Info."
        ComputeSurveyStage = res
        Exit Function
    End If
    
    ' Step 1: Read 6 observed drafts (all must be > 0)
    ap = SafeDbl(wsS.Cells(6, colIdx).Value, 0#)
    asb = SafeDbl(wsS.Cells(7, colIdx).Value, 0#)
    mp = SafeDbl(wsS.Cells(8, colIdx).Value, 0#)
    msb = SafeDbl(wsS.Cells(9, colIdx).Value, 0#)
    fp = SafeDbl(wsS.Cells(10, colIdx).Value, 0#)
    fsb = SafeDbl(wsS.Cells(11, colIdx).Value, 0#)
    
    If ap <= 0# Or asb <= 0# Or mp <= 0# Or msb <= 0# Or fp <= 0# Or fsb <= 0# Then
        res.Valid = False
        res.ErrMsg = "Incomplete drafts (all 6 drafts must be > 0)."
        ComputeSurveyStage = res
        Exit Function
    End If
    
    ' Formula: Observed Mean Drafts at Aft, Mid, Fwd
    '   Da_obs = (A_P + A_S) / 2
    '   Dm_obs = (M_P + M_S) / 2
    '   Df_obs = (F_P + F_S) / 2
    res.DaObs = (ap + asb) / 2#
    res.DmObs = (mp + msb) / 2#
    res.DfObs = (fp + fsb) / 2#
    
    ' Formula: Apparent Trim (positive = By Stern, negative = By Head)
    '   T_app = Da_obs - Df_obs
    res.AppTrim = res.DaObs - res.DfObs
    
    ' Step 2: Draft Mark Offsets (FP=0, positive towards AP)
    setAft = UCase$(Trim$(CStr(wsS.Cells(12, colIdx).Value)))
    setMid = UCase$(Trim$(CStr(wsS.Cells(13, colIdx).Value)))
    setFwd = UCase$(Trim$(CStr(wsS.Cells(14, colIdx).Value)))
    If setAft <> "B" Then setAft = "A"
    If setMid <> "B" Then setMid = "A"
    If setFwd <> "B" Then setFwd = "A"
    
    dAOff = SafeDbl(wsV.Cells(6, IIf(setAft = "A", 6, 7)).Value, 0#)
    dMOff = SafeDbl(wsV.Cells(7, IIf(setMid = "A", 6, 7)).Value, 0#)
    dFOff = SafeDbl(wsV.Cells(8, IIf(setFwd = "A", 6, 7)).Value, 0#)
    
    ' Geometric validity check: dF < (LBP/2 + dM) < (LBP + dA)
    If Not (dFOff < (lbp / 2# + dMOff) And (lbp / 2# + dMOff) < (lbp + dAOff)) Then
        res.Valid = False
        res.ErrMsg = "Invalid mark geometry: require dF < LBP/2 + dM < LBP + dA."
        ComputeSurveyStage = res
        Exit Function
    End If
    
    ' Formula: Length Between Marks (LBM)
    '   LBM_geom = (LBP + dA) - dF
    lbmGeom = (lbp + dAOff) - dFOff
    res.LBM = lbmGeom
    
    ' Optional manual LBM check when Fwd and Aft use the same mark set (tolerance <= 0.01 m)
    If setAft = setFwd And HasNumber(wsV.Cells(9, IIf(setAft = "A", 6, 7)).Value) Then
        lbmEntered = SafeDbl(wsV.Cells(9, IIf(setAft = "A", 6, 7)).Value, 0#)
        If lbmEntered > 0# Then
            If Abs(lbmEntered - lbmGeom) <= 0.01 Then
                res.LBM = lbmEntered
            Else
                res.Valid = False
                res.ErrMsg = "Manual LBM differs from geometric LBM by > 0.01 m."
                ComputeSurveyStage = res
                Exit Function
            End If
        End If
    End If
    
    ' Step 3: Perpendicular Draft Corrections
    ' Formula: Waterline slope s = T_app / LBM
    res.Slope = res.AppTrim / res.LBM
    
    ' Formula: Corrections to Perpendiculars (AP, MP, FP)
    '   dDa = -s * dA,   dDm = -s * dM,   dDf = -s * dF
    res.CorrA = -res.Slope * dAOff
    res.CorrM = -res.Slope * dMOff
    res.CorrF = -res.Slope * dFOff
    
    ' Formula: True Drafts at Perpendiculars
    '   Da = Da_obs + dDa,   Dm = Dm_obs + dDm,   Df = Df_obs + dDf
    res.Da = res.DaObs + res.CorrA
    res.Dm = res.DmObs + res.CorrM
    res.Df = res.DfObs + res.CorrF
    
    ' Formula: True Trim = Da - Df
    res.TrueTrim = res.Da - res.Df
    
    ' Step 4: Mean Drafts, Quarter Mean (QM), Deflection (Hog/Sag) & Keel Correction
    ' Formula:
    '   D_end = (Df + Da) / 2
    '   D_MoM = (D_end + Dm) / 2
    '   QM    = (D_MoM + Dm) / 2 = (Da + Df + 6 * Dm) / 8
    '   Deflection = Dm - D_end   (>0 Sag, <0 Hog)
    '   D_lookup   = QM - t_keel
    res.EndMean = (res.Df + res.Da) / 2#
    res.MoM = (res.EndMean + res.Dm) / 2#
    res.QM = CalcQM(res.Da, res.Dm, res.Df)
    res.Deflection = res.Dm - res.EndMean
    res.LookupDraft = res.QM - keel
    
    If res.LookupDraft <= 0# Then
        res.Valid = False
        res.ErrMsg = "Lookup draft (QM - Keel) must be > 0."
        ComputeSurveyStage = res
        Exit Function
    End If
    
    ' Step 5: Hydrostatic Lookup (Table CSV vs Manual Entry)
    hydroMode = UCase$(Trim$(CStr(wsS.Cells(16, colIdx).Value)))
    If hydroMode = "MANUAL" Then
        res.DispMean = SafeDbl(wsS.Cells(17, colIdx).Value, 0#)
        res.TPC = SafeDbl(wsS.Cells(18, colIdx).Value, 0#)
        res.LCF_Mid = LcfMidshipAftPos(SafeDbl(wsS.Cells(19, colIdx).Value, 0#), lbp)
        res.MTC_Minus = SafeDbl(wsS.Cells(20, colIdx).Value, 0#)
        res.MTC_Plus = SafeDbl(wsS.Cells(21, colIdx).Value, 0#)
        ' Formula: MTC_mean = (MTC_-0.5 + MTC_+0.5) / 2
        res.MTC_Mean = (res.MTC_Minus + res.MTC_Plus) / 2#
        res.Clamped = False
        If res.DispMean <= 0# Or res.TPC <= 0# Then
            res.Valid = False
            res.ErrMsg = "Enter valid Manual Disp and TPC (> 0)."
            ComputeSurveyStage = res
            Exit Function
        End If
    Else
        If nHydro < 2 Then
            res.Valid = False
            res.ErrMsg = "Hydrostatic Table needs at least 2 rows in Vessel_Info."
            ComputeSurveyStage = res
            Exit Function
        End If
        ' Linear interpolation at D_lookup, D_lookup - 0.5m, D_lookup + 0.5m
        luMid = LookupHydroFull(res.LookupDraft, hydroRows, nHydro, lbp)
        luM = LookupHydroFull(res.LookupDraft - 0.5, hydroRows, nHydro, lbp)
        luP = LookupHydroFull(res.LookupDraft + 0.5, hydroRows, nHydro, lbp)
        res.DispMean = luMid.Disp
        res.TPC = luMid.TPC
        res.LCF_Mid = luMid.LCF_Mid
        res.MTC_Mean = luMid.MTC
        res.MTC_Minus = luM.MTC
        res.MTC_Plus = luP.MTC
        res.Clamped = luMid.Clamped Or luM.Clamped Or luP.Clamped
    End If
    
    ' Formula: Rate of change of MTC per 1.0 m draft
    '   dM/dZ = MTC(+0.5m) - MTC(-0.5m)
    res.dMdZ = res.MTC_Plus - res.MTC_Minus
    
    ' Step 6: Nemoto 1st & 2nd Trim Corrections (mt)
    ' Formula (1st Trim Correction):
    '   FTC = (100 * T_true * TPC * LCF_mid) / LBP
    res.FTC = (100# * res.TrueTrim * res.TPC * res.LCF_Mid) / lbp
    
    ' Formula (2nd Trim Correction):
    '   STC = (50 * T_true^2 * (MTC_+0.5 - MTC_-0.5)) / LBP
    res.STC = (50# * (res.TrueTrim * res.TrueTrim) * res.dMdZ) / lbp
    
    ' Formula: Trim-Corrected Displacement (at table density)
    '   Disp_trim = Disp_mean + FTC + STC
    res.TrimCorrDisp = res.DispMean + res.FTC + res.STC
    
    ' Step 7: Dock Water Density Correction
    res.DockDens = SafeDbl(wsS.Cells(15, colIdx).Value, refDens)
    If res.DockDens <= 0# Then res.DockDens = refDens
    
    ' Formula:
    '   Disp_corr = Disp_trim * (rho_dock / rho_table)
    '   Density_Corr = Disp_corr - Disp_trim
    res.CorrDisp = res.TrimCorrDisp * (res.DockDens / refDens)
    res.DensCorr = res.CorrDisp - res.TrimCorrDisp
    
    ' Step 8: Deductibles, Net Displacement, DWT & Single-Stage Cargo Estimate
    bw = SafeDbl(wsS.Cells(23, colIdx).Value, 0#)
    fw = SafeDbl(wsS.Cells(24, colIdx).Value, 0#)
    hsfo = SafeDbl(wsS.Cells(25, colIdx).Value, 0#)
    vlsfo = SafeDbl(wsS.Cells(26, colIdx).Value, 0#)
    lsmgo = SafeDbl(wsS.Cells(27, colIdx).Value, 0#)
    lo = SafeDbl(wsS.Cells(28, colIdx).Value, 0#)
    oth = SafeDbl(wsS.Cells(29, colIdx).Value, 0#)
    
    ' Formula: Total Deductibles = BW + FW + HSFO + VLSFO + LSMGO + LO + Other
    res.TotDeduct = bw + fw + hsfo + vlsfo + lsmgo + lo + oth
    
    ' Formula: Net Displacement = Disp_corr - Total Deductibles
    res.NetDisp = res.CorrDisp - res.TotDeduct
    
    ' Formula: Deadweight (DWT) = Disp_corr - Lightship
    If lightship > 0# Then
        res.DWT = res.CorrDisp - lightship
    Else
        res.DWT = 0#
    End If
    
    ' Formula: Single-stage Cargo on Board estimate = DWT - Deductibles - Constant
    res.CargoOnBoard = res.DWT - res.TotDeduct - shipConst
    res.Valid = True
    ComputeSurveyStage = res
End Function

' ------------------------------------------------------------------------------
' MACRO: RunAllDraftSurveys
' Computes Initial, Intermediate & Final surveys, updates comparison & A4 Report
' ------------------------------------------------------------------------------
Public Sub RunAllDraftSurveys()
    Dim wsV As Worksheet, wsS As Worksheet
    Dim hydroRows() As HydroRow, nHydro As Long
    Dim st(0 To 2) As SurveyStageResult
    Dim sIdx As Long, colIdx As Long
    Dim pairMode As String, endIdx As Long
    Dim cargoLoaded As Double, targetCargo As Double, remCargo As Double
    Dim hasDiff As Boolean
    
    Set wsV = ThisWorkbook.Worksheets("Vessel_Info")
    Set wsS = ThisWorkbook.Worksheets("Draft_Survey")
    nHydro = LoadHydroTable(wsV, hydroRows)
    
    ' Compute all 3 stages: 0=Initial (Col C), 1=Intermediate (Col D), 2=Final (Col E)
    For sIdx = 0 To 2
        colIdx = 3 + sIdx
        st(sIdx) = ComputeSurveyStage(wsV, wsS, colIdx, hydroRows, nHydro)
        If st(sIdx).Valid Then
            wsS.Cells(32, colIdx).Value = st(sIdx).DaObs
            wsS.Cells(33, colIdx).Value = st(sIdx).DmObs
            wsS.Cells(34, colIdx).Value = st(sIdx).DfObs
            wsS.Cells(35, colIdx).Value = st(sIdx).AppTrim
            wsS.Cells(36, colIdx).Value = st(sIdx).LBM
            wsS.Cells(37, colIdx).Value = st(sIdx).CorrA
            wsS.Cells(38, colIdx).Value = st(sIdx).CorrM
            wsS.Cells(39, colIdx).Value = st(sIdx).CorrF
            wsS.Cells(40, colIdx).Value = st(sIdx).Da
            wsS.Cells(41, colIdx).Value = st(sIdx).Dm
            wsS.Cells(42, colIdx).Value = st(sIdx).Df
            wsS.Cells(43, colIdx).Value = st(sIdx).TrueTrim
            wsS.Cells(44, colIdx).Value = st(sIdx).EndMean
            wsS.Cells(45, colIdx).Value = st(sIdx).MoM
            wsS.Cells(46, colIdx).Value = st(sIdx).QM
            wsS.Cells(47, colIdx).Value = st(sIdx).Deflection
            wsS.Cells(48, colIdx).Value = st(sIdx).LookupDraft
            wsS.Cells(49, colIdx).Value = st(sIdx).DispMean
            wsS.Cells(50, colIdx).Value = st(sIdx).TPC
            wsS.Cells(51, colIdx).Value = st(sIdx).LCF_Mid
            wsS.Cells(52, colIdx).Value = st(sIdx).MTC_Mean
            wsS.Cells(53, colIdx).Value = st(sIdx).dMdZ
            wsS.Cells(54, colIdx).Value = st(sIdx).FTC
            wsS.Cells(55, colIdx).Value = st(sIdx).STC
            wsS.Cells(56, colIdx).Value = st(sIdx).TrimCorrDisp
            wsS.Cells(57, colIdx).Value = st(sIdx).DensCorr
            wsS.Cells(58, colIdx).Value = st(sIdx).CorrDisp
            wsS.Cells(59, colIdx).Value = st(sIdx).TotDeduct
            wsS.Cells(60, colIdx).Value = st(sIdx).NetDisp
            wsS.Cells(61, colIdx).Value = st(sIdx).DWT
            wsS.Cells(62, colIdx).Value = st(sIdx).CargoOnBoard
            wsS.Cells(63, colIdx).Value = IIf(st(sIdx).Clamped, "OK (Hydro Clamped)", "OK")
        Else
            wsS.Range(wsS.Cells(32, colIdx), wsS.Cells(62, colIdx)).ClearContents
            wsS.Cells(63, colIdx).Value = st(sIdx).ErrMsg
        End If
    Next sIdx
    
    ' Comparison pair: "0-2" (Initial -> Final) or "0-1" (Initial -> Intermediate)
    pairMode = Trim$(CStr(wsS.Range("C66").Value))
    If pairMode = "0-1" Then endIdx = 1 Else endIdx = 2
    
    targetCargo = SafeDbl(wsV.Range("C17").Value, 0#)
    wsS.Range("C68").Value = targetCargo
    
    hasDiff = False
    If st(0).Valid And st(endIdx).Valid Then
        ' Formula: Cargo Loaded (mt) = NetDisp(end) - NetDisp(initial)
        cargoLoaded = st(endIdx).NetDisp - st(0).NetDisp
        hasDiff = True
    ElseIf st(endIdx).Valid Then
        cargoLoaded = st(endIdx).CargoOnBoard
        hasDiff = True
    ElseIf st(0).Valid Then
        cargoLoaded = st(0).CargoOnBoard
        hasDiff = True
    End If
    
    If hasDiff Then
        ' Formula: Remaining Cargo for Trimming = Target Cargo (B/L) - Cargo Loaded
        remCargo = targetCargo - cargoLoaded
        wsS.Range("C67").Value = cargoLoaded
        wsS.Range("C69").Value = remCargo
        wsS.Range("C70").Value = "OK (" & IIf(endIdx = 1, "Initial -> Intermediate", "Initial -> Final") & ")"
    Else
        wsS.Range("C67").ClearContents
        wsS.Range("C69").ClearContents
        wsS.Range("C70").Value = "Complete Initial & Final/Intermediate drafts."
    End If
    
    ' Populate A4 Survey_Report sheet
    Call PopulateSurveyReport(wsV, wsS, st(0), st(endIdx), endIdx, cargoLoaded, hasDiff)
End Sub

' ------------------------------------------------------------------------------
' Populate the 1-page A4 print-ready "Survey_Report" sheet
' ------------------------------------------------------------------------------
Private Sub PopulateSurveyReport(ByVal wsV As Worksheet, ByVal wsS As Worksheet, _
                                 ByRef stInit As SurveyStageResult, ByRef stEnd As SurveyStageResult, _
                                 ByVal endIdx As Long, ByVal cargoLoaded As Double, ByVal hasDiff As Boolean)
    Dim wsR As Worksheet
    Dim endLbl As String, endCol As Long
    
    Set wsR = ThisWorkbook.Worksheets("Survey_Report")
    endLbl = IIf(endIdx = 1, "Intermediate", "Final")
    endCol = 3 + endIdx
    
    ' Header Banner
    wsR.Range("A4").Value = UCase$(CStr(wsV.Range("C5").Value))
    wsR.Range("B4").Value = CStr(wsV.Range("C6").Value)
    wsR.Range("C4").Value = CStr(wsV.Range("C7").Value)
    wsR.Range("D4").Value = CStr(wsV.Range("C8").Value)
    wsR.Range("E4").Value = CStr(wsV.Range("C9").Value)
    wsR.Range("F4").Value = CStr(wsV.Range("C10").Value)
    
    ' Info Strip
    wsR.Range("A6").Value = "Initial - " & endLbl & " Comparison"
    wsR.Range("C6").Value = CStr(wsS.Cells(5, 3).Value) & " / " & CStr(wsS.Cells(5, endCol).Value)
    wsR.Range("E6").Value = SafeDbl(wsV.Range("C12").Value)
    wsR.Range("F6").Value = Format$(SafeDbl(wsS.Cells(15, 3).Value, 1.025), "0.0000") & " / " & Format$(SafeDbl(wsS.Cells(15, endCol).Value, 1.025), "0.0000")
    
    ' Observed Drafts Table (Rows 10..12: Fwd, Mid, Aft)
    wsR.Range("E9").Value = endLbl & " Port"
    wsR.Range("F9").Value = endLbl & " Stbd"
    wsR.Range("G9").Value = endLbl & " Mean"
    
    wsR.Range("B10").Value = wsS.Cells(10, 3).Value: wsR.Range("C10").Value = wsS.Cells(11, 3).Value: wsR.Range("D10").Value = stInit.DfObs
    wsR.Range("E10").Value = wsS.Cells(10, endCol).Value: wsR.Range("F10").Value = wsS.Cells(11, endCol).Value: wsR.Range("G10").Value = stEnd.DfObs
    
    wsR.Range("B11").Value = wsS.Cells(8, 3).Value: wsR.Range("C11").Value = wsS.Cells(9, 3).Value: wsR.Range("D11").Value = stInit.DmObs
    wsR.Range("E11").Value = wsS.Cells(8, endCol).Value: wsR.Range("F11").Value = wsS.Cells(9, endCol).Value: wsR.Range("G11").Value = stEnd.DmObs
    
    wsR.Range("B12").Value = wsS.Cells(6, 3).Value: wsR.Range("C12").Value = wsS.Cells(7, 3).Value: wsR.Range("D12").Value = stInit.DaObs
    wsR.Range("E12").Value = wsS.Cells(6, endCol).Value: wsR.Range("F12").Value = wsS.Cells(7, endCol).Value: wsR.Range("G12").Value = stEnd.DaObs
    
    ' Left Column: CALCULATION (Cols B=Init, C=End, rows 16..31)
    wsR.Range("C15").Value = endLbl
    wsR.Range("G15").Value = endLbl
    wsR.Range("B16").Value = stInit.Df: wsR.Range("C16").Value = stEnd.Df
    wsR.Range("B17").Value = stInit.Dm: wsR.Range("C17").Value = stEnd.Dm
    wsR.Range("B18").Value = stInit.Da: wsR.Range("C18").Value = stEnd.Da
    wsR.Range("B19").Value = stInit.Deflection: wsR.Range("C19").Value = stEnd.Deflection
    wsR.Range("B20").Value = stInit.MoM: wsR.Range("C20").Value = stEnd.MoM
    wsR.Range("B21").Value = stInit.QM: wsR.Range("C21").Value = stEnd.QM
    wsR.Range("B22").Value = stInit.TrueTrim: wsR.Range("C22").Value = stEnd.TrueTrim
    wsR.Range("B23").Value = stInit.DispMean: wsR.Range("C23").Value = stEnd.DispMean
    wsR.Range("B24").Value = stInit.TPC: wsR.Range("C24").Value = stEnd.TPC
    wsR.Range("B25").Value = stInit.LCF_Mid: wsR.Range("C25").Value = stEnd.LCF_Mid
    wsR.Range("B26").Value = stInit.MTC_Mean: wsR.Range("C26").Value = stEnd.MTC_Mean
    wsR.Range("B27").Value = stInit.FTC: wsR.Range("C27").Value = stEnd.FTC
    wsR.Range("B28").Value = stInit.STC: wsR.Range("C28").Value = stEnd.STC
    wsR.Range("B29").Value = stInit.TrimCorrDisp: wsR.Range("C29").Value = stEnd.TrimCorrDisp
    wsR.Range("B30").Value = stInit.DensCorr: wsR.Range("C30").Value = stEnd.DensCorr
    wsR.Range("B31").Value = stInit.CorrDisp: wsR.Range("C31").Value = stEnd.CorrDisp
    
    ' Right Column: DEDUCTIBLES & RESULTS (Cols F=Init, G=End, rows 16..31)
    wsR.Range("F16").Value = wsV.Range("C14").Value: wsR.Range("G16").Value = wsV.Range("C14").Value
    wsR.Range("F17").Value = stInit.DWT: wsR.Range("G17").Value = stEnd.DWT
    wsR.Range("F18").Value = wsS.Cells(23, 3).Value: wsR.Range("G18").Value = wsS.Cells(23, endCol).Value
    wsR.Range("F19").Value = wsS.Cells(24, 3).Value: wsR.Range("G19").Value = wsS.Cells(24, endCol).Value
    wsR.Range("F20").Value = wsS.Cells(25, 3).Value: wsR.Range("G20").Value = wsS.Cells(25, endCol).Value
    wsR.Range("F21").Value = wsS.Cells(26, 3).Value: wsR.Range("G21").Value = wsS.Cells(26, endCol).Value
    wsR.Range("F22").Value = wsS.Cells(27, 3).Value: wsR.Range("G22").Value = wsS.Cells(27, endCol).Value
    wsR.Range("F23").Value = wsS.Cells(28, 3).Value: wsR.Range("G23").Value = wsS.Cells(28, endCol).Value
    wsR.Range("F24").Value = wsS.Cells(29, 3).Value: wsR.Range("G24").Value = wsS.Cells(29, endCol).Value
    wsR.Range("F25").Value = wsV.Range("C15").Value: wsR.Range("G25").Value = wsV.Range("C15").Value
    wsR.Range("F26").Value = stInit.TotDeduct: wsR.Range("G26").Value = stEnd.TotDeduct
    wsR.Range("F28").Value = stInit.NetDisp: wsR.Range("G28").Value = stEnd.NetDisp
    wsR.Range("G29").Value = IIf(hasDiff, cargoLoaded, 0#)
    wsR.Range("G30").Value = SafeDbl(wsV.Range("C17").Value)
    wsR.Range("G31").Value = IIf(hasDiff, SafeDbl(wsV.Range("C17").Value) - cargoLoaded, 0#)
End Sub

' ------------------------------------------------------------------------------
' Push Draft Survey true drafts to Cargo_Trimming (stageIdx: 1=Interm, 2=Final)
' ------------------------------------------------------------------------------
Public Sub PushFinalToTrimming()
    Call PushSurveyStageToTrimming(2)
End Sub

Public Sub PushIntermToTrimming()
    Call PushSurveyStageToTrimming(1)
End Sub

Private Sub PushSurveyStageToTrimming(ByVal stageIdx As Long)
    Dim wsS As Worksheet, wsC As Worksheet
    Dim colIdx As Long
    Set wsS = ThisWorkbook.Worksheets("Draft_Survey")
    Set wsC = ThisWorkbook.Worksheets("Cargo_Trimming")
    colIdx = 3 + stageIdx
    If Not HasNumber(wsS.Cells(40, colIdx).Value) Then
        MsgBox "Run Draft Survey first so true drafts are available.", vbExclamation, "Draft & Trim"
        Exit Sub
    End If
    wsC.Range("C10").Value = Round(SafeDbl(wsS.Cells(40, colIdx).Value), 3)
    wsC.Range("C11").Value = Round(SafeDbl(wsS.Cells(41, colIdx).Value), 3)
    wsC.Range("C12").Value = Round(SafeDbl(wsS.Cells(42, colIdx).Value), 3)
    wsC.Activate
    Call RunCargoTrimming
End Sub
