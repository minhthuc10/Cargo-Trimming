Attribute VB_Name = "modUtilities"
Option Explicit

' ==============================================================================
' MODULE: modUtilities
' PURPOSE: One-click master recalculation, Vessel Presets (Capesize 9-Hold,
'          Panamax 7-Hold, Demo MV Meridian), and native Excel A4 PDF Export.
' ==============================================================================

' ------------------------------------------------------------------------------
' MACRO: RecalculateAll
' Master pipeline: Trimming Table -> Draft Survey -> Cargo Trimming -> Loadable
' ------------------------------------------------------------------------------
Public Sub RecalculateAll()
    On Error GoTo ErrHandler
    Application.ScreenUpdating = False
    Call BuildTrimmingTable
    Call RunAllDraftSurveys
    Call RunCargoTrimming
    Call RunVoyageLoadable
    Application.ScreenUpdating = True
    MsgBox "All calculations updated successfully:" & vbCrLf & _
           "- Even-Keel Trimming Table" & vbCrLf & _
           "- Draft Survey & A4 Report" & vbCrLf & _
           "- Cargo Trimming & Pouring Sequence" & vbCrLf & _
           "- Multi-Port Voyage Loadable", vbInformation, "Mariner's Draft & Trim"
    Exit Sub
ErrHandler:
    Application.ScreenUpdating = True
    MsgBox "Recalculation error: " & Err.Description, vbExclamation, "Draft & Trim"
End Sub

' ------------------------------------------------------------------------------
' MACRO: ExportSurveyReportPDF
' Exports the 1-page A4 "Survey_Report" worksheet directly to PDF via Excel
' ------------------------------------------------------------------------------
Public Sub ExportSurveyReportPDF()
    Dim wsV As Worksheet, wsR As Worksheet
    Dim vName As String, outPath As Variant
    
    Call RunAllDraftSurveys
    Set wsV = ThisWorkbook.Worksheets("Vessel_Info")
    Set wsR = ThisWorkbook.Worksheets("Survey_Report")
    
    vName = Trim$(CStr(wsV.Range("C5").Value))
    If Len(vName) = 0 Then vName = "Draft-Survey"
    vName = Replace(vName, " ", "-")
    
    outPath = Application.GetSaveAsFilename( _
        InitialFileName:=vName & "-Draft-Survey-Report.pdf", _
        FileFilter:="PDF Files (*.pdf), *.pdf", _
        Title:="Export A4 Draft Survey Report as PDF")
    
    If VarType(outPath) = vbBoolean And outPath = False Then Exit Sub
    
    wsR.ExportAsFixedFormat _
        Type:=xlTypePDF, _
        Filename:=CStr(outPath), _
        Quality:=xlQualityStandard, _
        IncludeDocProperties:=True, _
        IgnorePrintAreas:=False, _
        OpenAfterPublish:=True
End Sub

' ------------------------------------------------------------------------------
' MACRO: LoadPanamax7Preset
' Loads the 7-Hold Panamax Bulk Carrier preset (MV Panamax Star) and recalculates
' ------------------------------------------------------------------------------
Public Sub LoadPanamax7Preset()
    Dim wsV As Worksheet, wsS As Worksheet, wsC As Worksheet
    Dim i As Long
    Dim lcgs As Variant, caps As Variant, hyd As Variant
    
    Application.ScreenUpdating = False
    Set wsV = ThisWorkbook.Worksheets("Vessel_Info")
    Set wsS = ThisWorkbook.Worksheets("Draft_Survey")
    Set wsC = ThisWorkbook.Worksheets("Cargo_Trimming")
    
    wsV.Range("C5").Value = "MV Panamax Star"
    wsV.Range("C6").Value = "9742108"
    wsV.Range("C7").Value = "Panama"
    wsV.Range("C8").Value = "Port Hedland"
    wsV.Range("C9").Value = "Qingdao"
    wsV.Range("C10").Value = "Iron Ore Fines"
    wsV.Range("C11").Value = 7
    wsV.Range("C12").Value = 220#
    wsV.Range("C13").Value = 1.025
    wsV.Range("C14").Value = 12800#
    wsV.Range("C15").Value = 180#
    wsV.Range("C16").Value = 0#
    wsV.Range("C17").Value = 72000#
    wsV.Range("C18").Value = 14.45
    wsV.Range("C19").Value = 14.75
    wsV.Range("C20").Value = 14.15
    wsV.Range("C21").Value = 318#
    wsV.Range("C22").Value = 350#
    wsV.Range("C23").Value = 100#
    
    ' Mark Offsets Set A & B
    wsV.Range("F6").Value = -5#: wsV.Range("G6").Value = -7#
    wsV.Range("F7").Value = 0#:  wsV.Range("G7").Value = 0#
    wsV.Range("F8").Value = 2.5: wsV.Range("G8").Value = 4#
    wsV.Range("F9").ClearContents: wsV.Range("G9").ClearContents
    
    lcgs = Array(-76#, -50.5, -25#, 0.5, 26#, 51.5, 76#)
    caps = Array(11200#, 13400#, 13400#, 13400#, 13400#, 13400#, 11800#)
    wsV.Range("E14:H22").ClearContents
    For i = 1 To 7
        wsV.Cells(13 + i, 5).Value = "CH" & CStr(i)
        wsV.Cells(13 + i, 6).Value = lcgs(i - 1)
        wsV.Cells(13 + i, 7).Value = caps(i - 1)
    Next i
    
    ' Hydrostatic Table (6.0m .. 15.0m)
    wsV.Range("A27:E125").ClearContents
    hyd = Array( _
        Array(6#, 32500#, 59.8, 790#, -2.4), _
        Array(7#, 38560#, 61.4, 832#, -1.5), _
        Array(8#, 44770#, 62.8, 870#, -0.6), _
        Array(9#, 51110#, 64#, 905#, 0.3), _
        Array(10#, 57565#, 65.1, 938#, 1.1), _
        Array(11#, 64120#, 66#, 966#, 1.9), _
        Array(12#, 70760#, 66.8, 992#, 2.6), _
        Array(13#, 77475#, 67.5, 1018#, 3.4), _
        Array(14#, 84260#, 68.2, 1044#, 4.1), _
        Array(15#, 91115#, 68.9, 1070#, 4.8))
    For i = 0 To UBound(hyd)
        wsV.Cells(27 + i, 1).Value = hyd(i)(0)
        wsV.Cells(27 + i, 2).Value = hyd(i)(1)
        wsV.Cells(27 + i, 3).Value = hyd(i)(2)
        wsV.Cells(27 + i, 4).Value = hyd(i)(3)
        wsV.Cells(27 + i, 5).Value = hyd(i)(4)
    Next i
    
    ' Sample Survey drafts (Initial, Intermediate, Final)
    wsS.Range("C6:C11").Value = Application.Transpose(Array(7.45, 7.49, 6.84, 6.88, 6.22, 6.26))
    wsS.Range("D6:D11").Value = Application.Transpose(Array(12.95, 12.99, 12.65, 12.69, 12.28, 12.32))
    wsS.Range("E6:E11").Value = Application.Transpose(Array(13.68, 13.72, 13.42, 13.46, 13.08, 13.12))
    wsS.Range("C15").Value = 1.022: wsS.Range("D15").Value = 1.023: wsS.Range("E15").Value = 1.023
    wsS.Range("C23:C29").Value = Application.Transpose(Array(22500#, 180#, 650#, 0#, 120#, 25#, 40#))
    wsS.Range("D23:D29").Value = Application.Transpose(Array(240#, 170#, 640#, 0#, 119#, 25#, 40#))
    wsS.Range("E23:E29").Value = Application.Transpose(Array(120#, 160#, 635#, 0#, 118#, 25#, 40#))
    
    ' Trimming defaults for 7-hold
    wsC.Range("C7").Value = 3500#: wsC.Range("C8").Value = 14.2
    wsC.Range("C10").Value = 13.7: wsC.Range("C11").Value = 13.44: wsC.Range("C12").Value = 13.1
    wsC.Range("F6").Value = 1: wsC.Range("G6").Value = 7
    wsC.Range("F7").Value = 1: wsC.Range("G7").Value = 4: wsC.Range("H7").Value = 7
    wsC.Range("H8").Value = 1200#
    
    Call BuildTrimmingTable
    Call RunAllDraftSurveys
    Call RunCargoTrimming
    Call RunVoyageLoadable
    Application.ScreenUpdating = True
    MsgBox "Loaded Panamax 7-Hold Preset (MV Panamax Star).", vbInformation, "Draft & Trim"
End Sub

' ------------------------------------------------------------------------------
' MACRO: LoadCapesize9Preset
' Loads the 9-Hold Capesize Bulk Carrier preset (MV Sakura Queen) and recalculates
' ------------------------------------------------------------------------------
Public Sub LoadCapesize9Preset()
    Dim wsV As Worksheet, wsS As Worksheet, wsC As Worksheet
    Dim i As Long
    Dim lcgs As Variant, caps As Variant, hyd As Variant
    
    Application.ScreenUpdating = False
    Set wsV = ThisWorkbook.Worksheets("Vessel_Info")
    Set wsS = ThisWorkbook.Worksheets("Draft_Survey")
    Set wsC = ThisWorkbook.Worksheets("Cargo_Trimming")
    
    wsV.Range("C5").Value = "MV Sakura Queen"
    wsV.Range("C6").Value = "9816542"
    wsV.Range("C7").Value = "Panama"
    wsV.Range("C8").Value = "Port Hedland"
    wsV.Range("C9").Value = "Qingdao"
    wsV.Range("C10").Value = "Iron Ore Fines"
    wsV.Range("C11").Value = 9
    wsV.Range("C12").Value = 285#
    wsV.Range("C13").Value = 1.025
    wsV.Range("C14").Value = 24500#
    wsV.Range("C15").Value = 320#
    wsV.Range("C16").Value = 0#
    wsV.Range("C17").Value = 178000#
    wsV.Range("C18").Value = 18.2
    wsV.Range("C19").Value = 18.58
    wsV.Range("C20").Value = 17.82
    wsV.Range("C21").Value = 402#
    wsV.Range("C22").Value = 450#
    wsV.Range("C23").Value = 100#
    
    wsV.Range("F6").Value = -8.5: wsV.Range("G6").Value = -10#
    wsV.Range("F7").Value = 0#:   wsV.Range("G7").Value = 0#
    wsV.Range("F8").Value = 3.2:  wsV.Range("G8").Value = 5#
    wsV.Range("F9").ClearContents: wsV.Range("G9").ClearContents
    
    lcgs = Array(-102#, -76.5, -51#, -25.5, 0#, 25.5, 51#, 76.5, 102#)
    caps = Array(18500#, 22400#, 22400#, 22400#, 22400#, 22400#, 22400#, 22400#, 19600#)
    wsV.Range("E14:H22").ClearContents
    For i = 1 To 9
        wsV.Cells(13 + i, 5).Value = "CH" & CStr(i)
        wsV.Cells(13 + i, 6).Value = lcgs(i - 1)
        wsV.Cells(13 + i, 7).Value = caps(i - 1)
    Next i
    
    wsV.Range("A27:E125").ClearContents
    hyd = Array( _
        Array(8#, 84500#, 112#, 1880#, -3.6), _
        Array(10#, 107200#, 115.2, 2040#, -2.1), _
        Array(12#, 130600#, 118.4, 2190#, -0.5), _
        Array(14#, 154600#, 121.1, 2340#, 1.1), _
        Array(16#, 179100#, 123.5, 2490#, 2.6), _
        Array(17#, 191520#, 124.6, 2565#, 3.4), _
        Array(18#, 204040#, 125.7, 2640#, 4.1), _
        Array(19#, 216660#, 126.8, 2715#, 4.8))
    For i = 0 To UBound(hyd)
        wsV.Cells(27 + i, 1).Value = hyd(i)(0)
        wsV.Cells(27 + i, 2).Value = hyd(i)(1)
        wsV.Cells(27 + i, 3).Value = hyd(i)(2)
        wsV.Cells(27 + i, 4).Value = hyd(i)(3)
        wsV.Cells(27 + i, 5).Value = hyd(i)(4)
    Next i
    
    wsS.Range("C6:C11").Value = Application.Transpose(Array(9.45, 9.49, 8.62, 8.66, 7.82, 7.86))
    wsS.Range("D6:D11").Value = Application.Transpose(Array(16.92, 16.96, 16.58, 16.62, 16.18, 16.22))
    wsS.Range("E6:E11").Value = Application.Transpose(Array(17.75, 17.79, 17.42, 17.46, 17#, 17.04))
    wsS.Range("C15").Value = 1.022: wsS.Range("D15").Value = 1.023: wsS.Range("E15").Value = 1.023
    wsS.Range("C23:C29").Value = Application.Transpose(Array(54000#, 280#, 1450#, 0#, 180#, 42#, 75#))
    wsS.Range("D23:D29").Value = Application.Transpose(Array(420#, 265#, 1440#, 0#, 178#, 42#, 75#))
    wsS.Range("E23:E29").Value = Application.Transpose(Array(250#, 255#, 1435#, 0#, 176#, 42#, 75#))
    
    wsC.Range("C7").Value = 6500#: wsC.Range("C8").Value = 18.2
    wsC.Range("C10").Value = 17.77: wsC.Range("C11").Value = 17.44: wsC.Range("C12").Value = 17.02
    wsC.Range("F6").Value = 1: wsC.Range("G6").Value = 9
    wsC.Range("F7").Value = 1: wsC.Range("G7").Value = 5: wsC.Range("H7").Value = 9
    wsC.Range("H8").Value = 2000#
    
    Call BuildTrimmingTable
    Call RunAllDraftSurveys
    Call RunCargoTrimming
    Call RunVoyageLoadable
    Application.ScreenUpdating = True
    MsgBox "Loaded Capesize 9-Hold Preset (MV Sakura Queen).", vbInformation, "Draft & Trim"
End Sub
