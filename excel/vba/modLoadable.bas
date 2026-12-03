Attribute VB_Name = "modLoadable"
Option Explicit

' ==============================================================================
' MODULE: modLoadable
' PURPOSE: Multi-Port Voyage Loadable Cargo Calculator (A -> B -> C -> D ...)
'          Models Outside-ECA, Inside-ECA, and In-Port consumption for HSFO,
'          VLSFO, LSMGO, and Fresh Water (with FW maker & Max FW Tank Cap),
'          FWA / DWA (Sea LL vs Port Draft), Hold Cubic Capacity (SF & Broken
'          Stowage %), Safety Margin, and Port-by-Port ROB & Estimated Drafts.
' ==============================================================================

Private Const FT3_LT_TO_M3_MT As Double = 0.027869625

' ------------------------------------------------------------------------------
' Convert Stowage Factor to m3/mt
' Formula:
'   M3MT  -> SF
'   FT3LT -> SF * 0.027869625
'   DENS  -> 1 / SF   (bulk density t/m3 -> specific volume m3/mt)
' ------------------------------------------------------------------------------
Public Function ConvertSfToM3Mt(ByVal valSf As Double, ByVal unitStr As String) As Double
    Dim u As String
    If valSf <= 0# Then
        ConvertSfToM3Mt = 0#
        Exit Function
    End If
    u = UCase$(Trim$(unitStr))
    If u = "FT3LT" Then
        ' Formula: m3/mt = (ft3/LT) * 0.027869625
        ConvertSfToM3Mt = valSf * FT3_LT_TO_M3_MT
    ElseIf u = "DENS" Then
        ' Formula: m3/mt = 1 / BulkDensity(t/m3)
        ConvertSfToM3Mt = 1# / valSf
    Else
        ConvertSfToM3Mt = valSf
    End If
End Function

' ------------------------------------------------------------------------------
' Helper: Simulate minimum FW ROB across entire voyage for a given starting FW
' Used by binary search to find exact minimum Starting FW honoring Max FW Cap.
' ------------------------------------------------------------------------------
Private Function SimMinFwAcrossVoyage(ByVal startFwVal As Double, ByVal maxFwCap As Double, _
                                      ByVal nPorts As Long, _
                                      ByRef dOut() As Double, ByRef dEca() As Double, ByRef pDays() As Double, _
                                      ByRef rOutFw() As Double, ByRef mOutFw() As Double, _
                                      ByRef rEcaFw() As Double, ByRef mEcaFw() As Double, _
                                      ByRef rPortFw() As Double, ByRef mPortFw() As Double, _
                                      ByRef supFw() As Double) As Double
    Dim fw As Double, minFw As Double, i As Long
    fw = startFwVal
    If maxFwCap > 0# And fw > maxFwCap Then fw = maxFwCap
    minFw = fw
    
    For i = 2 To nPorts
        ' Leg Outside ECA: FW <- FW - dOut * rate + dOut * made (capped at maxFwCap)
        fw = fw - dOut(i) * rOutFw(i) + dOut(i) * mOutFw(i)
        If maxFwCap > 0# And fw > maxFwCap Then fw = maxFwCap
        If fw < minFw Then minFw = fw
        
        ' Leg Inside ECA
        fw = fw - dEca(i) * rEcaFw(i) + dEca(i) * mEcaFw(i)
        If maxFwCap > 0# And fw > maxFwCap Then fw = maxFwCap
        If fw < minFw Then minFw = fw
        
        ' In-Port burn/make + FW supply
        fw = fw - pDays(i) * rPortFw(i) + pDays(i) * mPortFw(i) + supFw(i)
        If maxFwCap > 0# And fw > maxFwCap Then fw = maxFwCap
        If fw < minFw Then minFw = fw
    Next i
    SimMinFwAcrossVoyage = minFw
End Function

' ------------------------------------------------------------------------------
' MACRO: RunVoyageLoadable
' Executes full Multi-Port Voyage Loadable calculation on sheet "Voyage_Loadable"
' ------------------------------------------------------------------------------
Public Sub RunVoyageLoadable()
    Dim wsV As Worksheet, wsL As Worksheet
    Dim hydroRows() As HydroRow, nHydro As Long
    Dim holdCount As Long, lbp As Double, refDens As Double
    Dim lightship As Double, shipConst As Double, keel As Double, fwaMm As Double, maxFwCap As Double
    Dim holdNames() As String, holdLcgMid() As Double, holdCap() As Double
    
    Dim resDays As Double, marginMode As String, marginVal As Double
    Dim cubicOn As Boolean, sfMode As String, sfUnit As String, commonSf As Double, bsPct As Double, bsFactor As Double
    
    ' Port arrays (up to 8 ports, rows 21..28)
    Dim nPorts As Long, r As Long, i As Long, h As Long
    Dim pName(1 To 8) As String, pRole(1 To 8) As String, pFixCargo(1 To 8) As Double
    Dim pDraftOn(1 To 8) As Boolean, pMaxD(1 To 8) As Double, pDwaMode(1 To 8) As String
    Dim pDens(1 To 8) As Double, pSag(1 To 8) As Double
    Dim dOut(1 To 8) As Double, dEca(1 To 8) As Double, pDays(1 To 8) As Double
    Dim rOutHsfo(1 To 8) As Double, rOutVlsfo(1 To 8) As Double, rOutMgo(1 To 8) As Double, rOutFw(1 To 8) As Double, mOutFw(1 To 8) As Double
    Dim rEcaHsfo(1 To 8) As Double, rEcaVlsfo(1 To 8) As Double, rEcaMgo(1 To 8) As Double, rEcaFw(1 To 8) As Double, mEcaFw(1 To 8) As Double
    Dim rPortHsfo(1 To 8) As Double, rPortVlsfo(1 To 8) As Double, rPortMgo(1 To 8) As Double, rPortFw(1 To 8) As Double, mPortFw(1 To 8) As Double
    Dim bnkHsfo(1 To 8) As Double, bnkVlsfo(1 To 8) As Double, bnkMgo(1 To 8) As Double, supFw(1 To 8) As Double
    Dim arrBwIn(1 To 8) As Variant, depBwIn(1 To 8) As Variant
    
    ' ROB simulation state
    Dim curHsfo As Double, curVlsfo As Double, curMgo As Double, curFw As Double
    Dim curBw As Double, curLo As Double, curOth As Double
    Dim cumHsfo As Double, cumVlsfo As Double, cumMgo As Double, cumFw As Double
    Dim minHsfo As Double, minVlsfo As Double, minMgo As Double
    Dim arrRob(1 To 8, 1 To 8) As Double ' 1..7 items, 8=total
    Dim depRob(1 To 8, 1 To 8) As Double
    Dim arrCoeff(1 To 8) As Long, depCoeff(1 To 8) As Long
    Dim arrOff(1 To 8) As Double, depOff(1 To 8) As Double
    Dim solvedCoeff As Long, cargoOff As Double, totalFixedLoaded As Double
    Dim lastOutHsfo As Double, lastOutVlsfo As Double, lastOutMgo As Double, lastOutFw As Double
    Dim legHsfo As Double, legVlsfo As Double, legMgo As Double, fwTmp As Double
    Dim pHsfo As Double, pVlsfo As Double, pMgo As Double
    
    ' Constraints & Governing Result
    Dim hasLoadPort As Boolean
    Dim hasGov As Boolean, govW As Double, govLabel As String
    Dim wLim(1 To 8) As Double
    Dim effD As Double, lu As HydroLookupResult, dispMax As Double, fwaM As Double, dwaM As Double
    Dim chkCoeff As Long, chkOff As Double, robUsed As Double, stageTag As String
    Dim wCubic As Double, totCapM3 As Double, holdMaxMt(1 To 9) As Double, holdEnabled(1 To 9) As Boolean
    Dim rawSf As Double, sfM3 As Double, marginMt As Double, wLoadable As Double, totVoyCargo As Double
    Dim reqHsfo As Double, reqVlsfo As Double, reqMgo As Double, reqFw As Double, fwRes As Double
    Dim loFw As Double, hiFw As Double, midFw As Double, it As Long
    Dim arrCargo As Double, depCargo As Double, arrDisp As Double, depDisp As Double
    Dim estArrD As Double, estDepD As Double, clA As Boolean, clD As Boolean
    Dim rOut As Long, ratioCub As Double, warnStr As String
    
    Set wsV = ThisWorkbook.Worksheets("Vessel_Info")
    Set wsL = ThisWorkbook.Worksheets("Voyage_Loadable")
    
    ' Clear outputs
    wsL.Range("C44:C51").ClearContents
    wsL.Range("F44:F51").ClearContents
    wsL.Range("A55:O70").ClearContents
    wsL.Range("B72").Value = ""
    
    holdCount = CLng(ClampDbl(SafeDbl(wsV.Range("C11").Value, 9#), 7#, 9#))
    If holdCount <> 7 Then holdCount = 9
    lbp = SafeDbl(wsV.Range("C12").Value, 285#)
    refDens = SafeDbl(wsV.Range("C13").Value, 1.025)
    If refDens <= 0# Then refDens = 1.025
    lightship = SafeDbl(wsV.Range("C14").Value, 0#)
    shipConst = SafeDbl(wsV.Range("C15").Value, 0#)
    keel = SafeDbl(wsV.Range("C16").Value, 0#)
    fwaMm = SafeDbl(wsV.Range("C21").Value, 0#)
    maxFwCap = SafeDbl(wsV.Range("C22").Value, 0#)
    
    If maxFwCap <= 0# Then
        wsL.Range("B72").Value = "ERROR: Enter Max FW Tank Capacity (> 0) in Vessel_Info."
        Exit Sub
    End If
    If lightship <= 0# Then
        wsL.Range("B72").Value = "ERROR: Enter Lightship (> 0 mt) in Vessel_Info."
        Exit Sub
    End If
    
    Call ReadHoldLcgsMidship(wsV, holdCount, lbp, holdNames, holdLcgMid, holdCap)
    nHydro = LoadHydroTable(wsV, hydroRows)
    If nHydro < 2 Then
        wsL.Range("B72").Value = "ERROR: Enter >= 2 Hydrostatic rows in Vessel_Info."
        Exit Sub
    End If
    
    ' Read Starting ROB & Options
    curHsfo = SafeDbl(wsL.Range("C5").Value, 0#)
    curVlsfo = SafeDbl(wsL.Range("C6").Value, 0#)
    curMgo = SafeDbl(wsL.Range("C7").Value, 0#)
    curFw = SafeDbl(wsL.Range("C8").Value, 0#)
    If curFw > maxFwCap Then curFw = maxFwCap
    curBw = SafeDbl(wsL.Range("C9").Value, 0#)
    curLo = SafeDbl(wsL.Range("C10").Value, 0#)
    curOth = SafeDbl(wsL.Range("C11").Value, 0#)
    resDays = SafeDbl(wsL.Range("C12").Value, 0#)
    
    marginMode = UCase$(Trim$(CStr(wsL.Range("F5").Value)))
    marginVal = SafeDbl(wsL.Range("F6").Value, 0#)
    cubicOn = (UCase$(Trim$(CStr(wsL.Range("F7").Value))) <> "NO")
    sfMode = UCase$(Trim$(CStr(wsL.Range("F8").Value)))
    sfUnit = UCase$(Trim$(CStr(wsL.Range("F9").Value)))
    commonSf = SafeDbl(wsL.Range("F10").Value, 0#)
    bsPct = ClampDbl(SafeDbl(wsL.Range("F11").Value, 0#), 0#, 50#)
    ' Formula: Broken Stowage factor = 1 - BS% / 100
    bsFactor = 1# - bsPct / 100#
    
    ' Read Multi-Port Table (Rows 21..28)
    nPorts = 0
    hasLoadPort = False
    For r = 21 To 28
        If Len(Trim$(CStr(wsL.Cells(r, 1).Value))) > 0 Then
            nPorts = nPorts + 1
            pName(nPorts) = Trim$(CStr(wsL.Cells(r, 1).Value))
            pRole(nPorts) = UCase$(Trim$(CStr(wsL.Cells(r, 2).Value)))
            If pRole(nPorts) = "LOAD" Then hasLoadPort = True
            pFixCargo(nPorts) = SafeDbl(wsL.Cells(r, 3).Value, 0#)
            pDraftOn(nPorts) = (UCase$(Trim$(CStr(wsL.Cells(r, 4).Value))) = "YES")
            pMaxD(nPorts) = SafeDbl(wsL.Cells(r, 5).Value, 0#)
            pDwaMode(nPorts) = UCase$(Trim$(CStr(wsL.Cells(r, 6).Value)))
            pDens(nPorts) = SafeDbl(wsL.Cells(r, 7).Value, refDens)
            If pDens(nPorts) <= 0# Then pDens(nPorts) = refDens
            pSag(nPorts) = SafeDbl(wsL.Cells(r, 8).Value, 0#)
            
            ' Formula: Sea days = Distance (nm) / (24 * Speed (kn))
            If SafeDbl(wsL.Cells(r, 10).Value, 0#) > 0# Then
                dOut(nPorts) = SafeDbl(wsL.Cells(r, 9).Value, 0#) / (24# * SafeDbl(wsL.Cells(r, 10).Value, 1#))
            End If
            If SafeDbl(wsL.Cells(r, 12).Value, 0#) > 0# Then
                dEca(nPorts) = SafeDbl(wsL.Cells(r, 11).Value, 0#) / (24# * SafeDbl(wsL.Cells(r, 12).Value, 1#))
            End If
            pDays(nPorts) = SafeDbl(wsL.Cells(r, 13).Value, 0#)
            
            ' Burn rates (mt/day)
            rOutHsfo(nPorts) = SafeDbl(wsL.Cells(r, 14).Value, 0#)
            rOutVlsfo(nPorts) = SafeDbl(wsL.Cells(r, 15).Value, 0#)
            rOutMgo(nPorts) = SafeDbl(wsL.Cells(r, 16).Value, 0#)
            rOutFw(nPorts) = SafeDbl(wsL.Cells(r, 17).Value, 0#)
            mOutFw(nPorts) = SafeDbl(wsL.Cells(r, 18).Value, 0#)
            rEcaHsfo(nPorts) = SafeDbl(wsL.Cells(r, 19).Value, 0#)
            rEcaVlsfo(nPorts) = SafeDbl(wsL.Cells(r, 20).Value, 0#)
            rEcaMgo(nPorts) = SafeDbl(wsL.Cells(r, 21).Value, 0#)
            rEcaFw(nPorts) = SafeDbl(wsL.Cells(r, 22).Value, 0#)
            mEcaFw(nPorts) = SafeDbl(wsL.Cells(r, 23).Value, 0#)
            rPortHsfo(nPorts) = SafeDbl(wsL.Cells(r, 24).Value, 0#)
            rPortVlsfo(nPorts) = SafeDbl(wsL.Cells(r, 25).Value, 0#)
            rPortMgo(nPorts) = SafeDbl(wsL.Cells(r, 26).Value, 0#)
            rPortFw(nPorts) = SafeDbl(wsL.Cells(r, 27).Value, 0#)
            mPortFw(nPorts) = SafeDbl(wsL.Cells(r, 28).Value, 0#)
            bnkHsfo(nPorts) = SafeDbl(wsL.Cells(r, 29).Value, 0#)
            bnkVlsfo(nPorts) = SafeDbl(wsL.Cells(r, 30).Value, 0#)
            bnkMgo(nPorts) = SafeDbl(wsL.Cells(r, 31).Value, 0#)
            supFw(nPorts) = SafeDbl(wsL.Cells(r, 32).Value, 0#)
            arrBwIn(nPorts) = wsL.Cells(r, 33).Value
            depBwIn(nPorts) = wsL.Cells(r, 34).Value
        End If
    Next r
    
    If nPorts < 2 Or Not hasLoadPort Then
        wsL.Range("B72").Value = "ERROR: Define at least 2 ports with one port Role = LOAD."
        Exit Sub
    End If
    
    ' Step 1: Simulate Multi-Port ROB & Cargo Coefficients (A -> B -> C -> D...)
    solvedCoeff = 0: cargoOff = 0#: totalFixedLoaded = 0#
    cumHsfo = 0#: cumVlsfo = 0#: cumMgo = 0#: cumFw = 0#
    minHsfo = 0#: minVlsfo = 0#: minMgo = 0#
    
    For i = 1 To nPorts
        If i = 1 Then
            ' Start port: Starting ROB = Departure ROB directly
            If pRole(1) = "LOAD" Then
                solvedCoeff = 1
            ElseIf pRole(1) = "LOAD_FIXED" Then
                cargoOff = cargoOff + pFixCargo(1)
                totalFixedLoaded = totalFixedLoaded + pFixCargo(1)
            End If
            arrCoeff(1) = 0: arrOff(1) = 0#
            depCoeff(1) = solvedCoeff: depOff(1) = cargoOff
            arrRob(1, 1) = curHsfo: arrRob(1, 2) = curVlsfo: arrRob(1, 3) = curMgo: arrRob(1, 4) = curFw
            arrRob(1, 5) = curBw: arrRob(1, 6) = curLo: arrRob(1, 7) = curOth
            arrRob(1, 8) = curHsfo + curVlsfo + curMgo + curFw + curBw + curLo + curOth
            For h = 1 To 8: depRob(1, h) = arrRob(1, h): Next h
        Else
            If dOut(i) > 0# Or dEca(i) > 0# Or i = 2 Then
                lastOutHsfo = rOutHsfo(i): lastOutVlsfo = rOutVlsfo(i)
                lastOutMgo = rOutMgo(i): lastOutFw = rOutFw(i)
            End If
            
            ' Formula: Sea leg consumption = dOut * rate_out + dEca * rate_eca
            legHsfo = dOut(i) * rOutHsfo(i) + dEca(i) * rEcaHsfo(i)
            legVlsfo = dOut(i) * rOutVlsfo(i) + dEca(i) * rEcaVlsfo(i)
            legMgo = dOut(i) * rOutMgo(i) + dEca(i) * rEcaMgo(i)
            
            ' FW across sea leg with tank capacity cap
            fwTmp = curFw - dOut(i) * rOutFw(i) + dOut(i) * mOutFw(i)
            If fwTmp > maxFwCap Then fwTmp = maxFwCap
            fwTmp = fwTmp - dEca(i) * rEcaFw(i) + dEca(i) * mEcaFw(i)
            If fwTmp > maxFwCap Then fwTmp = maxFwCap
            
            curHsfo = curHsfo - legHsfo: curVlsfo = curVlsfo - legVlsfo: curMgo = curMgo - legMgo: curFw = fwTmp
            cumHsfo = cumHsfo - legHsfo: cumVlsfo = cumVlsfo - legVlsfo: cumMgo = cumMgo - legMgo
            If cumHsfo < minHsfo Then minHsfo = cumHsfo
            If cumVlsfo < minVlsfo Then minVlsfo = cumVlsfo
            If cumMgo < minMgo Then minMgo = cumMgo
            If HasNumber(arrBwIn(i)) Then curBw = SafeDbl(arrBwIn(i), curBw)
            
            arrCoeff(i) = solvedCoeff: arrOff(i) = cargoOff
            arrRob(i, 1) = curHsfo: arrRob(i, 2) = curVlsfo: arrRob(i, 3) = curMgo: arrRob(i, 4) = curFw
            arrRob(i, 5) = curBw: arrRob(i, 6) = curLo: arrRob(i, 7) = curOth
            arrRob(i, 8) = curHsfo + curVlsfo + curMgo + curFw + curBw + curLo + curOth
            
            ' In-port consumption + bunkering/supply
            ' Formula: Port burn = pDays * rate_port; Dep ROB = Arr ROB - Port burn + Bunkering
            pHsfo = pDays(i) * rPortHsfo(i)
            pVlsfo = pDays(i) * rPortVlsfo(i)
            pMgo = pDays(i) * rPortMgo(i)
            curHsfo = curHsfo - pHsfo + bnkHsfo(i)
            curVlsfo = curVlsfo - pVlsfo + bnkVlsfo(i)
            curMgo = curMgo - pMgo + bnkMgo(i)
            curFw = curFw - pDays(i) * rPortFw(i) + pDays(i) * mPortFw(i) + supFw(i)
            If curFw > maxFwCap Then curFw = maxFwCap
            
            cumHsfo = cumHsfo - pHsfo + bnkHsfo(i)
            cumVlsfo = cumVlsfo - pVlsfo + bnkVlsfo(i)
            cumMgo = cumMgo - pMgo + bnkMgo(i)
            If cumHsfo < minHsfo Then minHsfo = cumHsfo
            If cumVlsfo < minVlsfo Then minVlsfo = cumVlsfo
            If cumMgo < minMgo Then minMgo = cumMgo
            If HasNumber(depBwIn(i)) Then curBw = SafeDbl(depBwIn(i), curBw)
            
            ' Update cargo state on departure based on port role
            If pRole(i) = "LOAD" Then
                solvedCoeff = 1
            ElseIf pRole(i) = "LOAD_FIXED" Then
                cargoOff = cargoOff + pFixCargo(i)
                totalFixedLoaded = totalFixedLoaded + pFixCargo(i)
            ElseIf pRole(i) = "DISCH" Then
                solvedCoeff = 0
                cargoOff = 0#
            End If
            depCoeff(i) = solvedCoeff: depOff(i) = cargoOff
            depRob(i, 1) = curHsfo: depRob(i, 2) = curVlsfo: depRob(i, 3) = curMgo: depRob(i, 4) = curFw
            depRob(i, 5) = curBw: depRob(i, 6) = curLo: depRob(i, 7) = curOth
            depRob(i, 8) = curHsfo + curVlsfo + curMgo + curFw + curBw + curLo + curOth
        End If
    Next i
    
    ' Minimum Required Starting ROB (including Reserve Days)
    ' Formula: ReqStart = max(0, -minCumDelta) + ReserveDays * SeaBurnRate
    reqHsfo = IIf(-minHsfo > 0#, -minHsfo, 0#) + resDays * lastOutHsfo
    reqVlsfo = IIf(-minVlsfo > 0#, -minVlsfo, 0#) + resDays * lastOutVlsfo
    reqMgo = IIf(-minMgo > 0#, -minMgo, 0#) + resDays * lastOutMgo
    
    ' Binary search minimum starting FW so FW never dips below fwReserve while honoring maxFwCap
    fwRes = resDays * lastOutFw
    If SimMinFwAcrossVoyage(0#, maxFwCap, nPorts, dOut, dEca, pDays, rOutFw, mOutFw, rEcaFw, mEcaFw, rPortFw, mPortFw, supFw) >= fwRes Then
        reqFw = 0#
    ElseIf SimMinFwAcrossVoyage(maxFwCap, maxFwCap, nPorts, dOut, dEca, pDays, rOutFw, mOutFw, rEcaFw, mEcaFw, rPortFw, mPortFw, supFw) < fwRes Then
        reqFw = maxFwCap
    Else
        loFw = 0#: hiFw = maxFwCap
        For it = 1 To 28
            midFw = 0.5 * (loFw + hiFw)
            If SimMinFwAcrossVoyage(midFw, maxFwCap, nPorts, dOut, dEca, pDays, rOutFw, mOutFw, rEcaFw, mEcaFw, rPortFw, mPortFw, supFw) >= fwRes Then
                hiFw = midFw
            Else
                loFw = midFw
            End If
        Next it
        reqFw = hiFw
    End If
    
    ' Step 2: Evaluate Draft / Loadline Constraints across ALL ports
    hasGov = False: govW = 1E+30: govLabel = ""
    For i = 1 To nPorts
        wLim(i) = 0#
        If pDraftOn(i) And pMaxD(i) > 0# Then
            ' Formula: Effective draft for table lookup = MaxDraft - Keel - Sag
            effD = pMaxD(i) - keel - pSag(i)
            If effD > 0# Then
                If pRole(i) = "LOAD" Or pRole(i) = "LOAD_FIXED" Then
                    chkCoeff = depCoeff(i): chkOff = depOff(i): robUsed = depRob(i, 8): stageTag = "Dep"
                ElseIf pRole(i) = "DISCH" Then
                    chkCoeff = arrCoeff(i): chkOff = arrOff(i): robUsed = arrRob(i, 8): stageTag = "Arr"
                Else
                    chkCoeff = arrCoeff(i): chkOff = arrOff(i)
                    If depRob(i, 8) >= arrRob(i, 8) Then
                        robUsed = depRob(i, 8): stageTag = "Dep"
                    Else
                        robUsed = arrRob(i, 8): stageTag = "Arr"
                    End If
                End If
                
                lu = LookupHydroFull(effD, hydroRows, nHydro, lbp)
                If pDwaMode(i) = "SEALL" Then
                    ' Formula (Sea Loadline with FWA / DWA):
                    '   Disp_max = Disp_table(effD)  [at reference seawater density]
                    '   FWA (m)  = Vessel_FWA_mm / 1000   (or Disp / (4000 * TPC))
                    '   DWA (m)  = FWA * (rho_ref - rho_port) / (rho_ref - 1.000)
                    dispMax = lu.Disp
                    If fwaMm > 0# Then
                        fwaM = fwaMm / 1000#
                    Else
                        fwaM = SafeDiv(dispMax, 4000# * lu.TPC, 0#)
                    End If
                    If fwaM > 0# And pDens(i) < refDens And refDens > 1# Then
                        dwaM = fwaM * ((refDens - pDens(i)) / (refDens - 1#))
                    Else
                        dwaM = 0#
                    End If
                Else
                    ' Formula (Port Draft at local dock density):
                    '   Disp_max = Disp_table(effD) * (rho_port / rho_ref)
                    dispMax = lu.Disp * (pDens(i) / refDens)
                End If
                
                If chkCoeff = 1 Then
                    ' Formula: W_limit = (Disp_max - Lightship - Constant - ROB_stage) - CargoOffset
                    wLim(i) = (dispMax - lightship - shipConst - robUsed) - chkOff
                    If Not hasGov Or wLim(i) < govW Then
                        hasGov = True
                        govW = wLim(i)
                        govLabel = pName(i) & " (" & IIf(pDwaMode(i) = "SEALL", "Sea LL", stageTag) & " " & Format$(pMaxD(i), "0.00") & "m)"
                    End If
                End If
            End If
        End If
    Next i
    
    ' Step 3: Hold Cubic Capacity Constraint (Rows 33..41)
    wCubic = 0#: totCapM3 = 0#
    For h = 1 To 9
        If h <= holdCount Then
            wsL.Cells(32 + h, 1).Value = holdNames(h)
            wsL.Cells(32 + h, 3).Value = holdCap(h)
            holdEnabled(h) = (UCase$(Trim$(CStr(wsL.Cells(32 + h, 2).Value))) <> "NO")
            If sfMode = "PER_HOLD" Then
                rawSf = SafeDbl(wsL.Cells(32 + h, 4).Value, commonSf)
            Else
                rawSf = commonSf
                wsL.Cells(32 + h, 4).Value = commonSf
            End If
            sfM3 = ConvertSfToM3Mt(rawSf, sfUnit)
            If holdEnabled(h) And holdCap(h) > 0# And sfM3 > 0# Then
                ' Formula: Hold Max Cubic Weight (mt) = (HoldCap_m3 * (1 - BS%/100)) / SF_m3_per_mt
                holdMaxMt(h) = (holdCap(h) * bsFactor) / sfM3
                totCapM3 = totCapM3 + holdCap(h)
                wCubic = wCubic + holdMaxMt(h)
            Else
                holdMaxMt(h) = 0#
            End If
            wsL.Cells(32 + h, 5).Value = holdMaxMt(h)
        Else
            wsL.Range(wsL.Cells(32 + h, 1), wsL.Cells(32 + h, 6)).ClearContents
        End If
    Next h
    
    If cubicOn And wCubic > 0# Then
        If Not hasGov Or (wCubic - totalFixedLoaded) < govW Then
            hasGov = True
            govW = wCubic - totalFixedLoaded
            govLabel = "Hold Cubic Capacity (" & Format$(totCapM3, "#,##0") & " m3)"
        End If
    End If
    
    If Not hasGov Then
        wsL.Range("B72").Value = "ERROR: Enable at least one Port Draft Limit or Hold Cubic check."
        Exit Sub
    End If
    
    ' Step 4: Safety Margin & Final Loadable Cargo
    ' Formula:
    '   If PCT: marginMt = max(0, govW) * marginVal / 100
    '   Else:   marginMt = marginVal
    '   W_loadable = max(0, govW - marginMt)
    If marginMode = "PCT" Then
        marginMt = IIf(govW > 0#, govW * marginVal / 100#, 0#)
    Else
        marginMt = marginVal
    End If
    wLoadable = govW - marginMt
    If wLoadable < 0# Then wLoadable = 0#
    totVoyCargo = wLoadable + totalFixedLoaded
    
    ' Proportional per-hold share
    If wCubic > 0# Then
        ratioCub = totVoyCargo / wCubic
        If ratioCub > 1# Then ratioCub = 1#
        For h = 1 To holdCount
            wsL.Cells(32 + h, 6).Value = IIf(holdEnabled(h), holdMaxMt(h) * ratioCub, 0#)
        Next h
    End If
    
    ' Write KPI Summary (Rows 44..51)
    wsL.Range("C44").Value = wLoadable
    wsL.Range("C45").Value = totVoyCargo
    wsL.Range("C46").Value = govLabel
    wsL.Range("C47").Value = marginMt
    wsL.Range("C48").Value = SafeDiv(totVoyCargo, wCubic, 0#)
    wsL.Range("C49").Value = wCubic
    
    wsL.Range("F44").Value = reqHsfo
    wsL.Range("F45").Value = reqVlsfo
    wsL.Range("F46").Value = reqMgo
    wsL.Range("F47").Value = reqFw
    wsL.Range("F48").Value = maxFwCap
    wsL.Range("F49").Value = resDays
    
    ' Step 5: Write Port-by-Port ROB, Displacement & Estimated Drafts (Rows 55..70)
    rOut = 55
    warnStr = ""
    For i = 1 To nPorts
        arrCargo = arrCoeff(i) * wLoadable + arrOff(i)
        If arrCargo < 0# Then arrCargo = 0#
        depCargo = depCoeff(i) * wLoadable + depOff(i)
        If depCargo < 0# Then depCargo = 0#
        
        ' Formula: Disp = Lightship + Constant + Total_ROB + CargoOnBoard
        arrDisp = lightship + shipConst + arrRob(i, 8) + arrCargo
        depDisp = lightship + shipConst + depRob(i, 8) + depCargo
        
        ' Formula: Est. Draft = LookupDraft(Disp * (rho_ref / rho_port)) + Keel
        estArrD = LookupDraftByDisp(arrDisp * (refDens / pDens(i)), hydroRows, nHydro, clA) + keel
        estDepD = LookupDraftByDisp(depDisp * (refDens / pDens(i)), hydroRows, nHydro, clD) + keel
        
        If i > 1 And rOut <= 70 Then
            wsL.Cells(rOut, 1).Value = pName(i)
            wsL.Cells(rOut, 2).Value = "Arr"
            For h = 1 To 8: wsL.Cells(rOut, 2 + h).Value = arrRob(i, h): Next h
            wsL.Cells(rOut, 11).Value = arrCargo
            wsL.Cells(rOut, 12).Value = arrDisp
            wsL.Cells(rOut, 13).Value = estArrD
            wsL.Cells(rOut, 14).Value = IIf(pDraftOn(i), pMaxD(i), "")
            wsL.Cells(rOut, 15).Value = IIf(pDraftOn(i) And wLim(i) > 0#, wLim(i), "")
            rOut = rOut + 1
        End If
        
        If rOut <= 70 Then
            wsL.Cells(rOut, 1).Value = pName(i)
            wsL.Cells(rOut, 2).Value = "Dep"
            For h = 1 To 8: wsL.Cells(rOut, 2 + h).Value = depRob(i, h): Next h
            wsL.Cells(rOut, 11).Value = depCargo
            wsL.Cells(rOut, 12).Value = depDisp
            wsL.Cells(rOut, 13).Value = estDepD
            wsL.Cells(rOut, 14).Value = IIf(pDraftOn(i), pMaxD(i), "")
            wsL.Cells(rOut, 15).Value = IIf(pDraftOn(i) And wLim(i) > 0#, wLim(i), "")
            rOut = rOut + 1
        End If
        
        If arrRob(i, 1) < 0# Or depRob(i, 1) < 0# Or arrRob(i, 2) < 0# Or depRob(i, 2) < 0# Or arrRob(i, 3) < 0# Or depRob(i, 3) < 0# Or arrRob(i, 4) < 0# Or depRob(i, 4) < 0# Then
            warnStr = warnStr & pName(i) & ": Negative ROB detected! "
        End If
    Next i
    
    wsL.Range("B72").Value = IIf(Len(warnStr) > 0, "WARNING: " & warnStr, "OK - Governing: " & govLabel)
End Sub
