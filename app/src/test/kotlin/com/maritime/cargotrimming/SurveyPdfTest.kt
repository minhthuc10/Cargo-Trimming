package com.maritime.cargotrimming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurveyPdfTest {

    @Test
    fun fromJson_parsesComparisonReportFieldsAccurately() {
        val json = """
            {
              "title": "DRAFT SURVEY REPORT",
              "isCompare": true,
              "endColLabel": "Final",
              "banner": [
                {"label": "VESSEL", "value": "MV MERIDIAN"},
                {"label": "PORT", "value": "PORT HEDLAND"}
              ],
              "infoStrip": [
                {"label": "CARGO", "value": "IRON ORE"}
              ],
              "observedRows": [
                {
                  "station": "FWD",
                  "initPort": "5.100",
                  "initStbd": "5.120",
                  "initMean": "5.110",
                  "initCorr": "5.105",
                  "endPort": "10.200",
                  "endStbd": "10.220",
                  "endMean": "10.210",
                  "endCorr": "10.205"
                }
              ],
              "observedNote": "Marks A/B verified",
              "calcRows": [
                {"type": "band", "label": "HYDROSTATICS"},
                {"type": "row", "label": "Mean Draft", "col1": "5.110 m", "col2": "10.210 m", "tone": "subtle"}
              ],
              "deductRows": [
                {"type": "row", "label": "Ballast", "col1": "1200.0 mt", "col2": "100.0 mt", "tone": "none"}
              ],
              "resultRows": [
                {"type": "row", "label": "Cargo Loaded", "col1": "9,800.92 mt", "col2": "", "tone": "strong"}
              ],
              "remark": "All tanks sounded dry.",
              "signatures": [
                {"label": "Chief Officer", "name": "C/O", "date": "2026-12-14"}
              ],
              "pageFooter": "Page 1 of 1"
            }
        """.trimIndent()

        val report = SurveyPdf.fromJson(json)
        assertEquals("DRAFT SURVEY REPORT", report.title)
        assertTrue(report.isCompare)
        assertEquals("Final", report.endColLabel)
        assertEquals(2, report.banner.size)
        assertEquals("MV MERIDIAN", report.banner[0].value)
        assertEquals(1, report.observedRows.size)
        assertEquals("10.205", report.observedRows[0].endCorr)
        assertEquals(2, report.calcRows.size)
        assertEquals("subtle", report.calcRows[1].tone)
        assertEquals(1, report.signatures.size)
        assertEquals("2026-12-14", report.signatures[0].date)
    }

    @Test
    fun fromJson_handlesJsonNullValuesWithoutLiteralNullString() {
        val json = """
            {
              "title": null,
              "mode": "single",
              "endColLabel": null,
              "observedNote": null,
              "remark": null,
              "pageFooter": null,
              "banner": [{"label": null, "value": null}],
              "infoStrip": [{"label": "IMO", "value": null}],
              "observedRows": [{"station": "MID", "initPort": null, "endCorr": null}],
              "calcRows": [{"type": null, "label": null, "col1": null, "col2": null, "tone": null}],
              "signatures": [{"label": null, "name": null, "date": null}]
            }
        """.trimIndent()

        val report = SurveyPdf.fromJson(json)
        assertEquals("DRAFT SURVEY REPORT", report.title)
        assertFalse(report.isCompare)
        assertEquals("Final", report.endColLabel)
        assertEquals("", report.observedNote)
        assertEquals("", report.remark)
        assertEquals("Page 1 of 1", report.pageFooter)
        assertEquals("", report.banner[0].label)
        assertEquals("-", report.banner[0].value)
        assertEquals("-", report.infoStrip[0].value)
        assertEquals("-", report.observedRows[0].initPort)
        assertEquals("-", report.observedRows[0].endCorr)
        assertEquals("row", report.calcRows[0].type)
        assertEquals("", report.calcRows[0].col1)
        assertEquals("none", report.calcRows[0].tone)
        assertEquals("", report.signatures[0].name)
    }

    @Test
    fun fromJson_handlesEmptyMinimalObject() {
        val report = SurveyPdf.fromJson("{}")
        assertEquals("DRAFT SURVEY REPORT", report.title)
        assertTrue(report.isCompare)
        assertTrue(report.banner.isEmpty())
        assertTrue(report.infoStrip.isEmpty())
        assertTrue(report.observedRows.isEmpty())
        assertTrue(report.signatures.isEmpty())
    }

    @Test
    fun fromJson_parsesUnifiedSheetRowsAndMetaRows() {
        val json = """
            {
              "title": "DRAFT SURVEY REPORT",
              "subtitle": "INITIAL–FINAL • LOADING",
              "endColHeader": "FINAL SURVEY",
              "metaRows": [
                {"left": "Vessel: MV SAKURA QUEEN", "right": "Flag: PANAMA"}
              ],
              "sheetRows": [
                {"label": "QUARTER MEAN (MMC)", "col1": "15.998", "col2": "16.500", "highlight": true},
                {"label": "CARGO LOADED", "col1": "9,800.92 MT / 9,646.13 LT", "col2": "", "highlight": true, "span": true}
              ]
            }
        """.trimIndent()

        val report = SurveyPdf.fromJson(json)
        assertEquals("INITIAL–FINAL • LOADING", report.subtitle)
        assertEquals("FINAL SURVEY", report.endColHeader)
        assertEquals(1, report.metaRows.size)
        assertEquals("Vessel: MV SAKURA QUEEN", report.metaRows[0].left)
        assertEquals(2, report.sheetRows.size)
        assertTrue(report.sheetRows[0].highlight)
        assertTrue(report.sheetRows[1].span)
        assertEquals("9,800.92 MT / 9,646.13 LT", report.sheetRows[1].col1)
    }
}
