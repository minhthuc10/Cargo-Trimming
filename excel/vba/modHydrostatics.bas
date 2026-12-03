Attribute VB_Name = "modHydrostatics"
Option Explicit

' ==============================================================================
' MODULE: modHydrostatics
' PURPOSE: Unified coordinate conversions (AP vs Midship), 1D Hydrostatic table
'          linear interpolation, and Even-Keel Trimming Table generation.
'
' SIGN CONVENTIONS:
'   - Trim:  By Stern = Positive (+), Trim = Da - Df > 0
'            By Head  = Negative (-), Trim = Da - Df < 0
'   - LCF & Hold LCG (Midship datum):
'            Aft of Midship = Positive (+)
'            Fwd of Midship = Negative (-)
' ==============================================================================

Public Type HydroRow
    Draft As Double
    Disp As Double
    TPC As Double
    MTC As Double
    LCF As Double
End Type

Public Type HydroLookupResult
    Valid As Boolean
    Clamped As Boolean
    Draft As Double
    Disp As Double
    TPC As Double
    MTC As Double
    LCF_Raw As Double
    LCF_Mid As Double
End Type

Public Type TrimLookupResult
    Valid As Boolean
    Clamped As Boolean
    Draft As Double
    Disp As Double
    TPC As Double
    MTC As Double
    LCF_Mid As Double
    Sinkage As Double
    dA(1 To 9) As Double
    dF(1 To 9) As Double
    dTrim(1 To 9) As Double
End Type

' ------------------------------------------------------------------------------
' Helper: Safe numeric conversion (returns defaultVal if blank or non-numeric)
' ------------------------------------------------------------------------------
Public Function SafeDbl(ByVal v As Variant, Optional ByVal defaultVal As Double = 0#) As Double
    Dim s As String
    If IsError(v) Or IsEmpty(v) Or IsNull(v) Then
        SafeDbl = defaultVal
        Exit Function
    End If
    If IsNumeric(v) Then
        SafeDbl = CDbl(v)
        Exit Function
    End If
    s = Trim$(CStr(v))
    If Len(s) = 0 Then
        SafeDbl = defaultVal
        Exit Function
    End If
    s = Replace(s, ",", ".")
    If IsNumeric(s) Then
        SafeDbl = CDbl(s)
    Else
        SafeDbl = defaultVal
    End If
End Function

Public Function HasNumber(ByVal v As Variant) As Boolean
    Dim s As String
    If IsError(v) Or IsEmpty(v) Or IsNull(v) Then
        HasNumber = False
        Exit Function
    End If
    If IsNumeric(v) Then
        HasNumber = True
        Exit Function
    End If
    s = Replace(Trim$(CStr(v)), ",", ".")
    HasNumber = (Len(s) > 0 And IsNumeric(s))
End Function

' ------------------------------------------------------------------------------
' Linear interpolation helper
' Formula: Lerp(a, b, f) = a + (b - a) * f
' ------------------------------------------------------------------------------
Public Function Lerp(ByVal a As Double, ByVal b As Double, ByVal f As Double) As Double
    ' Formula: y = a + (b - a) * f
    Lerp = a + (b - a) * f
End Function

Public Function SafeDiv(ByVal numer As Double, ByVal denom As Double, Optional ByVal fallback As Double = 0#) As Double
    If Abs(denom) > 0.000000000001 Then
        SafeDiv = numer / denom
    Else
        SafeDiv = fallback
    End If
End Function

' ------------------------------------------------------------------------------
' Clamp value into [lo, hi]
' Formula: Clamp(x, lo, hi) = min(max(x, lo), hi)
' ------------------------------------------------------------------------------
Public Function ClampDbl(ByVal x As Double, ByVal lo As Double, ByVal hi As Double) As Double
    If x < lo Then
        ClampDbl = lo
    ElseIf x > hi Then
        ClampDbl = hi
    Else
        ClampDbl = x
    End If
End Function

' ------------------------------------------------------------------------------
' Convert LCF to unified Midship datum (+Aft / -Fwd)
' Formula:
'   If |LCF| >= 0.25 * LBP  (detected as AP datum, positive forward):
'       LCF_mid = (LBP / 2) - LCF_AP
'   Else (already Midship datum):
'       LCF_mid = LCF
' ------------------------------------------------------------------------------
Public Function LcfMidshipAftPos(ByVal lcfVal As Double, ByVal lbp As Double) As Double
    If lbp > 0# And Abs(lcfVal) >= 0.25 * lbp Then
        ' Formula: LCF_mid (+Aft/-Fwd) = LBP/2 - LCF_AP
        LcfMidshipAftPos = (lbp / 2#) - lcfVal
    Else
        LcfMidshipAftPos = lcfVal
    End If
End Function

' ------------------------------------------------------------------------------
' Distance of LCF measured forward from AP (clamped to [0.1*LBP, 0.9*LBP])
' Formula: x_LCF,AP = Clamp(LBP/2 - LCF_mid, 0.1*LBP, 0.9*LBP)
' Used to split delta Trim into Aft and Fwd draft changes:
'   rA = x_LCF,AP / LBP,   rF = 1 - rA
' ------------------------------------------------------------------------------
Public Function LcfFromAp(ByVal lcfVal As Double, ByVal lbp As Double) As Double
    Dim lcfMid As Double
    lcfMid = LcfMidshipAftPos(lcfVal, lbp)
    ' Formula: x_LCF,AP = Clamp(LBP/2 - LCF_mid, 0.1*LBP, 0.9*LBP)
    LcfFromAp = ClampDbl((lbp / 2#) - lcfMid, 0.1 * lbp, 0.9 * lbp)
End Function

' ------------------------------------------------------------------------------
' Quarter Mean (Mean of Means of Means / MMM)
' Formula:
'   D_end = (Df + Da) / 2
'   D_MoM = (D_end + Dm) / 2
'   QM    = (D_MoM + Dm) / 2 = (Da + Df + 6 * Dm) / 8
' ------------------------------------------------------------------------------
Public Function CalcQM(ByVal da As Double, ByVal dm As Double, ByVal df As Double) As Double
    ' Formula: QM = (Da + Df + 6 * Dm) / 8
    CalcQM = (da + df + 6# * dm) / 8#
End Function

' ------------------------------------------------------------------------------
' Resolve Hold LCGs (CH1 = Fwd ... CHn = Aft) into unified Midship (+Aft / -Fwd)
' Rules:
'   1) If all LCG >= 0 and LCG(CH1) > LCG(CHn) (AP datum):
'        LCG_mid(i) = LBP/2 - LCG(i)
'   2) Else if LCG(CH1) > LCG(CHn) (Midship +Fwd/-Aft):
'        LCG_mid(i) = -LCG(i)
'   3) Else (already Midship +Aft/-Fwd):
'        LCG_mid(i) = LCG(i)
' ------------------------------------------------------------------------------
Public Sub ReadHoldLcgsMidship(ByVal wsV As Worksheet, ByVal holdCount As Long, ByVal lbp As Double, _
                               ByRef holdNames() As String, ByRef holdLcgMid() As Double, ByRef holdCap() As Double)
    Dim rawLcg() As Double
    Dim i As Long
    Dim allNonNeg As Boolean
    
    ReDim holdNames(1 To holdCount)
    ReDim holdLcgMid(1 To holdCount)
    ReDim holdCap(1 To holdCount)
    ReDim rawLcg(1 To holdCount)
    
    allNonNeg = True
    For i = 1 To holdCount
        holdNames(i) = Trim$(CStr(wsV.Cells(13 + i, 5).Value))
        If Len(holdNames(i)) = 0 Then holdNames(i) = "CH" & CStr(i)
        rawLcg(i) = SafeDbl(wsV.Cells(13 + i, 6).Value, 0#)
        holdCap(i) = SafeDbl(wsV.Cells(13 + i, 7).Value, 0#)
        If rawLcg(i) < 0# Then allNonNeg = False
    Next i
    
    For i = 1 To holdCount
        If allNonNeg And rawLcg(1) > rawLcg(holdCount) And lbp > 0# Then
            ' Formula (AP -> Midship +Aft/-Fwd): LCG_mid = LBP/2 - LCG_AP
            holdLcgMid(i) = (lbp / 2#) - rawLcg(i)
        ElseIf rawLcg(1) > rawLcg(holdCount) Then
            ' Formula (Midship +Fwd/-Aft -> +Aft/-Fwd): LCG_mid = -LCG
            holdLcgMid(i) = -rawLcg(i)
        Else
            holdLcgMid(i) = rawLcg(i)
        End If
        ' Write resolved LCG_mid back to Vessel_Info col H for transparency
        wsV.Cells(13 + i, 8).Value = Round(holdLcgMid(i), 3)
    Next i
End Sub

' ------------------------------------------------------------------------------
' Load and sort 1D Hydrostatic Table from Vessel_Info (rows 27..150, cols A..E)
' ------------------------------------------------------------------------------
Public Function LoadHydroTable(ByVal wsV As Worksheet, ByRef rows() As HydroRow) As Long
    Dim r As Long, cnt As Long, i As Long, j As Long
    Dim d As Double, disp As Double, tpc As Double, mtc As Double, lcf As Double
    Dim tmp As HydroRow
    
    cnt = 0
    ReDim rows(1 To 150)
    For r = 27 To 150
        If HasNumber(wsV.Cells(r, 1).Value) And HasNumber(wsV.Cells(r, 3).Value) And HasNumber(wsV.Cells(r, 4).Value) Then
            d = SafeDbl(wsV.Cells(r, 1).Value)
            disp = SafeDbl(wsV.Cells(r, 2).Value, 0#)
            tpc = SafeDbl(wsV.Cells(r, 3).Value)
            mtc = SafeDbl(wsV.Cells(r, 4).Value)
            lcf = SafeDbl(wsV.Cells(r, 5).Value)
            If d > 0# And tpc > 0# And mtc > 0# Then
                cnt = cnt + 1
                rows(cnt).Draft = d
                rows(cnt).Disp = disp
                rows(cnt).TPC = tpc
                rows(cnt).MTC = mtc
                rows(cnt).LCF = lcf
            End If
        End If
    Next r
    
    If cnt = 0 Then
        LoadHydroTable = 0
        Exit Function
    End If
    
    ReDim Preserve rows(1 To cnt)
    ' Insertion sort ascending by Draft
    For i = 2 To cnt
        tmp = rows(i)
        j = i - 1
        Do While j >= 1
            If rows(j).Draft > tmp.Draft Then
                rows(j + 1) = rows(j)
                j = j - 1
            Else
                Exit Do
            End If
        Loop
        rows(j + 1) = tmp
    Next i
    
    LoadHydroTable = cnt
End Function

' ------------------------------------------------------------------------------
' Linearly interpolate Hydrostatic Table at targetDraft (clamped at bounds)
' Formula:
'   f = (D_target - D_0) / (D_1 - D_0)
'   Val = Val_0 + (Val_1 - Val_0) * f
' ------------------------------------------------------------------------------
Public Function LookupHydroFull(ByVal targetDraft As Double, ByRef rows() As HydroRow, _
                                ByVal nRows As Long, ByVal lbp As Double) As HydroLookupResult
    Dim res As HydroLookupResult
    Dim lo As Long, hi As Long, mid As Long
    Dim span As Double, f As Double
    
    If nRows <= 0 Then
        res.Valid = False
        LookupHydroFull = res
        Exit Function
    End If
    
    res.Valid = True
    res.Draft = targetDraft
    
    If nRows = 1 Or targetDraft <= rows(1).Draft Then
        res.Clamped = (targetDraft < rows(1).Draft)
        res.Disp = rows(1).Disp
        res.TPC = rows(1).TPC
        res.MTC = rows(1).MTC
        res.LCF_Raw = rows(1).LCF
        res.LCF_Mid = LcfMidshipAftPos(res.LCF_Raw, lbp)
        LookupHydroFull = res
        Exit Function
    End If
    
    If targetDraft >= rows(nRows).Draft Then
        res.Clamped = (targetDraft > rows(nRows).Draft)
        res.Disp = rows(nRows).Disp
        res.TPC = rows(nRows).TPC
        res.MTC = rows(nRows).MTC
        res.LCF_Raw = rows(nRows).LCF
        res.LCF_Mid = LcfMidshipAftPos(res.LCF_Raw, lbp)
        LookupHydroFull = res
        Exit Function
    End If
    
    ' Binary search for bracketing interval [lo, hi]
    lo = 1
    hi = nRows
    Do While lo + 1 < hi
        mid = (lo + hi) \ 2
        If rows(mid).Draft <= targetDraft Then
            lo = mid
        Else
            hi = mid
        End If
    Loop
    
    span = rows(hi).Draft - rows(lo).Draft
    If span > 0.000000001 Then
        ' Formula: f = (D_target - D_lo) / (D_hi - D_lo)
        f = (targetDraft - rows(lo).Draft) / span
    Else
        f = 0#
    End If
    
    res.Clamped = False
    res.Disp = Lerp(rows(lo).Disp, rows(hi).Disp, f)
    res.TPC = Lerp(rows(lo).TPC, rows(hi).TPC, f)
    res.MTC = Lerp(rows(lo).MTC, rows(hi).MTC, f)
    res.LCF_Raw = Lerp(rows(lo).LCF, rows(hi).LCF, f)
    res.LCF_Mid = LcfMidshipAftPos(res.LCF_Raw, lbp)
    LookupHydroFull = res
End Function

' ------------------------------------------------------------------------------
' Inverse hydrostatic lookup: find Draft from Table-Density Displacement
' Formula:
'   f = (Disp_target - Disp_lo) / (Disp_hi - Disp_lo)
'   Draft = Draft_lo + (Draft_hi - Draft_lo) * f
' ------------------------------------------------------------------------------
Public Function LookupDraftByDisp(ByVal targetDispTable As Double, ByRef rows() As HydroRow, _
                                  ByVal nRows As Long, ByRef outClamped As Boolean) As Double
    Dim lo As Long, hi As Long, mid As Long
    Dim span As Double, f As Double
    
    outClamped = False
    If nRows <= 0 Or targetDispTable <= 0# Then
        LookupDraftByDisp = 0#
        Exit Function
    End If
    If nRows = 1 Or targetDispTable <= rows(1).Disp Then
        outClamped = (targetDispTable < rows(1).Disp)
        LookupDraftByDisp = rows(1).Draft
        Exit Function
    End If
    If targetDispTable >= rows(nRows).Disp Then
        outClamped = (targetDispTable > rows(nRows).Disp)
        LookupDraftByDisp = rows(nRows).Draft
        Exit Function
    End If
    
    lo = 1
    hi = nRows
    Do While lo + 1 < hi
        mid = (lo + hi) \ 2
        If rows(mid).Disp <= targetDispTable Then
            lo = mid
        Else
            hi = mid
        End If
    Loop
    
    span = rows(hi).Disp - rows(lo).Disp
    If span > 0.000000001 Then
        ' Formula: f = (Disp_target - Disp_lo) / (Disp_hi - Disp_lo)
        f = (targetDispTable - rows(lo).Disp) / span
    Else
        f = 0#
    End If
    LookupDraftByDisp = Lerp(rows(lo).Draft, rows(hi).Draft, f)
End Function

' ------------------------------------------------------------------------------
' Compute Even-Keel Trimming Table deltas (dA, dF, dTrim per unitW) at targetDraft
'
' FORMULAS (per unitW, default 100 mt):
'   1. Mean Sinkage (m):
'        Sink = unitW / (TPC * 100)
'   2. Aft / Fwd trim split ratios around LCF:
'        x_LCF,AP = Clamp(LBP/2 - LCF_mid, 0.1*LBP, 0.9*LBP)
'        rA = x_LCF,AP / LBP
'        rF = 1 - rA
'   3. For each Hold i with Midship coordinate LCG_mid(i) (+Aft / -Fwd):
'        arm(i)   = LCG_mid(i) - LCF_mid                  (lever arm aft of LCF, m)
'        dTrim(i) = (unitW * arm(i)) / (MTC * 100)        (change of trim, m / unitW)
'        dA(i)    = Sink + dTrim(i) * rA                  (change of Aft draft, m / unitW)
'        dF(i)    = Sink - dTrim(i) * rF                  (change of Fwd draft, m / unitW)
' ------------------------------------------------------------------------------
Public Function LookupTrimDeltas(ByVal targetDraft As Double, ByRef rows() As HydroRow, ByVal nRows As Long, _
                                 ByVal lbp As Double, ByVal unitW As Double, _
                                 ByRef holdLcgMid() As Double, ByVal holdCount As Long) As TrimLookupResult
    Dim lu As HydroLookupResult
    Dim res As TrimLookupResult
    Dim xLcfAp As Double, rA As Double, rF As Double
    Dim sink As Double, arm As Double, dT As Double
    Dim i As Long
    
    lu = LookupHydroFull(targetDraft, rows, nRows, lbp)
    If Not lu.Valid Then
        res.Valid = False
        LookupTrimDeltas = res
        Exit Function
    End If
    
    ' Formula: Mean Sinkage (m) = unitW / (TPC * 100)
    sink = unitW / (lu.TPC * 100#)
    
    ' Formula: rA = x_LCF,AP / LBP, rF = 1 - rA
    xLcfAp = LcfFromAp(lu.LCF_Mid, lbp)
    rA = xLcfAp / lbp
    rF = 1# - rA
    
    res.Valid = True
    res.Clamped = lu.Clamped
    res.Draft = targetDraft
    res.Disp = lu.Disp
    res.TPC = lu.TPC
    res.MTC = lu.MTC
    res.LCF_Mid = lu.LCF_Mid
    res.Sinkage = sink
    
    For i = 1 To holdCount
        ' Formula: Lever arm aft of LCF = LCG_mid(i) - LCF_mid
        arm = holdLcgMid(i) - lu.LCF_Mid
        ' Formula: dTrim (m / unitW) = (unitW * arm) / (MTC * 100)
        dT = (unitW * arm) / (lu.MTC * 100#)
        ' Formula: dA = Sink + dTrim * rA;  dF = Sink - dTrim * rF
        res.dTrim(i) = dT
        res.dA(i) = sink + dT * rA
        res.dF(i) = sink - dT * rF
    Next i
    
    LookupTrimDeltas = res
End Function

' ------------------------------------------------------------------------------
' MACRO: BuildTrimmingTable
' Generates the full Even-Keel Trimming Table on sheet "Trimming_Table"
' ------------------------------------------------------------------------------
Public Sub BuildTrimmingTable()
    Dim wsV As Worksheet, wsT As Worksheet
    Dim rows() As HydroRow, nRows As Long
    Dim holdCount As Long, lbp As Double, unitW As Double
    Dim holdNames() As String, holdLcgMid() As Double, holdCap() As Double
    Dim minD As Double, maxD As Double, d As Double
    Dim drafts() As Double, nDrafts As Long, i As Long, h As Long, rOut As Long
    Dim td As TrimLookupResult
    Dim qDraft As Double
    
    Set wsV = ThisWorkbook.Worksheets("Vessel_Info")
    Set wsT = ThisWorkbook.Worksheets("Trimming_Table")
    
    holdCount = CLng(ClampDbl(SafeDbl(wsV.Range("C11").Value, 9#), 7#, 9#))
    If holdCount <> 7 Then holdCount = 9
    lbp = SafeDbl(wsV.Range("C12").Value, 285#)
    unitW = SafeDbl(wsV.Range("C23").Value, 100#)
    If unitW <= 0# Then unitW = 100#
    
    Call ReadHoldLcgsMidship(wsV, holdCount, lbp, holdNames, holdLcgMid, holdCap)
    nRows = LoadHydroTable(wsV, rows)
    If nRows < 2 Then
        wsT.Range("B4").Value = "ERROR: Enter at least 2 valid hydrostatic rows in Vessel_Info."
        Exit Sub
    End If
    
    ' Build draft grid: minDraft, integer meters between min..max, maxDraft
    minD = rows(1).Draft
    maxD = rows(nRows).Draft
    ReDim drafts(1 To 40)
    nDrafts = 1
    drafts(1) = minD
    d = Int(minD) + 1#
    Do While d < maxD - 0.001 And nDrafts < 39
        nDrafts = nDrafts + 1
        drafts(nDrafts) = d
        d = d + 1#
    Loop
    If maxD > drafts(nDrafts) + 0.001 Then
        nDrafts = nDrafts + 1
        drafts(nDrafts) = maxD
    End If
    
    ' Clear previous output ranges
    wsT.Range("A11:O35").ClearContents
    wsT.Range("A39:O63").ClearContents
    wsT.Range("A67:O91").ClearContents
    
    ' Update hold headers across all 3 tables (AFT, FWD, TRIM)
    For h = 1 To 9
        If h <= holdCount Then
            wsT.Cells(10, 6 + h).Value = holdNames(h)
            wsT.Cells(38, 6 + h).Value = holdNames(h)
            wsT.Cells(66, 6 + h).Value = holdNames(h)
            wsT.Cells(6, 6 + h).Value = holdNames(h)
        Else
            wsT.Cells(10, 6 + h).Value = "-"
            wsT.Cells(38, 6 + h).Value = "-"
            wsT.Cells(66, 6 + h).Value = "-"
            wsT.Cells(6, 6 + h).Value = "-"
        End If
    Next h
    
    wsT.Range("B4").Value = "Unit: per " & Format$(unitW, "0") & " mt | Draft range " & Format$(minD, "0.00") & " - " & Format$(maxD, "0.00") & " m"
    
    ' Populate Table 1 (dA), Table 2 (dF), Table 3 (dTrim)
    For i = 1 To nDrafts
        If i > 25 Then Exit For
        td = LookupTrimDeltas(drafts(i), rows, nRows, lbp, unitW, holdLcgMid, holdCount)
        
        ' Table 1: Delta AFT Draft (m per unitW)
        rOut = 10 + i
        wsT.Cells(rOut, 1).Value = td.Draft
        wsT.Cells(rOut, 2).Value = td.Disp
        wsT.Cells(rOut, 3).Value = td.TPC
        wsT.Cells(rOut, 4).Value = td.MTC
        wsT.Cells(rOut, 5).Value = td.LCF_Mid
        wsT.Cells(rOut, 6).Value = td.Sinkage
        For h = 1 To holdCount
            wsT.Cells(rOut, 6 + h).Value = td.dA(h)
        Next h
        
        ' Table 2: Delta FWD Draft (m per unitW)
        rOut = 38 + i
        wsT.Cells(rOut, 1).Value = td.Draft
        wsT.Cells(rOut, 2).Value = td.Disp
        wsT.Cells(rOut, 3).Value = td.TPC
        wsT.Cells(rOut, 4).Value = td.MTC
        wsT.Cells(rOut, 5).Value = td.LCF_Mid
        wsT.Cells(rOut, 6).Value = td.Sinkage
        For h = 1 To holdCount
            wsT.Cells(rOut, 6 + h).Value = td.dF(h)
        Next h
        
        ' Table 3: Delta Trim (m per unitW)
        rOut = 66 + i
        wsT.Cells(rOut, 1).Value = td.Draft
        wsT.Cells(rOut, 2).Value = td.Disp
        wsT.Cells(rOut, 3).Value = td.TPC
        wsT.Cells(rOut, 4).Value = td.MTC
        wsT.Cells(rOut, 5).Value = td.LCF_Mid
        wsT.Cells(rOut, 6).Value = td.Sinkage
        For h = 1 To holdCount
            wsT.Cells(rOut, 6 + h).Value = td.dTrim(h)
        Next h
    Next i
    
    ' Live Lookup row (Row 7 = dA, Row 8 = dF at query draft in C5)
    qDraft = SafeDbl(wsT.Range("C5").Value, (minD + maxD) / 2#)
    td = LookupTrimDeltas(qDraft, rows, nRows, lbp, unitW, holdLcgMid, holdCount)
    wsT.Range("E5").Value = td.Disp
    wsT.Range("G5").Value = td.TPC
    wsT.Range("I5").Value = td.MTC
    wsT.Range("K5").Value = td.LCF_Mid
    wsT.Range("M5").Value = td.Sinkage
    For h = 1 To 9
        If h <= holdCount Then
            wsT.Cells(7, 6 + h).Value = td.dA(h)
            wsT.Cells(8, 6 + h).Value = td.dF(h)
        Else
            wsT.Cells(7, 6 + h).ClearContents
            wsT.Cells(8, 6 + h).ClearContents
        End If
    Next h
End Sub
