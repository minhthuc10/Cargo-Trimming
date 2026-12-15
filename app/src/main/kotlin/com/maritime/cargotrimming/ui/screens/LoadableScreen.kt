package com.maritime.cargotrimming.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.i18n.MaritimeStrings
import com.maritime.cargotrimming.ui.components.AlertBanner
import com.maritime.cargotrimming.ui.components.KeyValueRow
import com.maritime.cargotrimming.ui.components.MaritimeCard
import com.maritime.cargotrimming.ui.components.NumInputField
import com.maritime.cargotrimming.ui.components.SegmentedBar
import com.maritime.cargotrimming.ui.components.fmt
import com.maritime.cargotrimming.ui.components.fmtComma
import com.maritime.cargotrimming.ui.components.fmtSigned
import com.maritime.cargotrimming.ui.theme.MaritimeGreen
import com.maritime.cargotrimming.viewmodel.AppUiState
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel

@Composable
fun LoadableScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel,
    onCopyReport: (String) -> Unit
) {
    val req = ui.loadableRequest
    val res = ui.loadableResult

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Sub-tab: Voyage & Calc | ROB Table
        SegmentedBar(
            options = listOf("0" to strings.tabLoadable, "1" to strings.tabRob),
            selectedKey = ui.loadableSubTab.toString(),
            onSelect = { vm.selectLoadableSubTab(it.toInt()) }
        )

        if (ui.loadableSubTab == 1) {
            // ==================== DEDICATED ROB SUMMARY & INLINE OVERRIDES TAB ====================
            RobSummarySubScreen(ui = ui, strings = strings, vm = vm, onCopyReport = onCopyReport)
            Spacer(Modifier.height(16.dp))
            return
        }

        // ==================== HERO RESULT CARD ====================
        MaritimeCard(
            title = strings.maxLoadableCargo,
            trailing = {
                if (res.valid) {
                    FilledTonalButton(onClick = { onCopyReport(vm.generateLoadableTextReport()) }) {
                        Text(strings.copyLoadableReport, fontSize = 11.sp)
                    }
                }
            }
        ) {
            if (!res.valid) {
                AlertBanner(res.error ?: "Invalid Loadable inputs", isError = true)
            } else {
                Text(
                    text = "${fmtComma(res.wLoadable, 1)} MT",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaritimeGreen
                )
                res.governing?.let { gov ->
                    Text(
                        text = "${strings.governingLimit}: ${gov.label}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(gov.detail, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(6.dp))
                KeyValueRow("Sea + Port = Total", "${fmt(res.seaDays, 2)}d (${fmtComma(res.totDistOut, 0)}+${fmtComma(res.totDistEca, 0)} NM) + ${fmt(res.inportDays, 1)}d = ${fmt(res.totalDays, 2)}d")
                KeyValueRow("Fuel Cons (HS/VL/MGO)", "${fmt(res.totHsfo, 1)} / ${fmt(res.totVlsfo, 1)} / ${fmt(res.totMgo, 1)} mt")
                KeyValueRow("FW Cons − Made = Net", "${fmt(res.totFwCons, 1)} − ${fmt(res.totFwMade, 1)} = ${fmtSigned(res.totFwNet, 1)} mt")
                KeyValueRow("Est. Dep / Arr Draft", "${fmt(res.estDepDraft, 2)} m / ${fmt(res.estArrDraft, 2)} m")
                res.cubicFillPct?.let { fill ->
                    KeyValueRow("Cubic Fill (${fmtComma(res.wCubic, 0)} mt max)", "${fmt(fill, 1)}%")
                }
                if (res.marginMt > 0) {
                    KeyValueRow("Safety Margin Deducted", "−${fmtComma(res.marginMt, 1)} mt")
                }
                res.robWarnings.forEach { w ->
                    Spacer(Modifier.height(4.dp))
                    AlertBanner(w, isError = false)
                }
                res.robOverrideWarnings.forEach { w ->
                    Spacer(Modifier.height(4.dp))
                    AlertBanner(w, isError = false)
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { vm.applyLoadableAsTargetCargo() }, modifier = Modifier.fillMaxWidth()) {
                    Text(strings.applyAsTargetBl)
                }
            }
        }

        // All Constraints Comparison
        if (res.valid && res.constraints.isNotEmpty()) {
            MaritimeCard(title = strings.allConstraints) {
                res.constraints.forEach { c ->
                    val isGov = res.governing?.id == c.id
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isGov) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .padding(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = (if (isGov) "★ " else "") + c.label,
                                fontSize = 12.sp,
                                fontWeight = if (isGov) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (isGov) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${fmtComma(c.maxCargoMt, 1)} mt",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Text(c.detail, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Starting ROB & Reserve (clean 2-3 col rows for phones)
        MaritimeCard(title = strings.startRob) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { vm.pullRobFromSurvey() }, modifier = Modifier.weight(1f)) {
                    Text(strings.pullFromSurvey, fontSize = 11.sp)
                }
                FilledTonalButton(onClick = { vm.autoFillMinStartRob() }, modifier = Modifier.weight(1f)) {
                    Text(strings.autoFillMinRob, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NumInputField("HSFO", req.robHsfo, { v -> vm.updateLoadable { it.copy(robHsfo = v ?: 0.0) } }, Modifier.weight(1f), 1)
                NumInputField("VLSFO", req.robVlsfo, { v -> vm.updateLoadable { it.copy(robVlsfo = v ?: 0.0) } }, Modifier.weight(1f), 1)
                NumInputField("LSMGO", req.robMgo, { v -> vm.updateLoadable { it.copy(robMgo = v ?: 0.0) } }, Modifier.weight(1f), 1)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NumInputField("FW", req.robFw, { v -> vm.updateLoadable { it.copy(robFw = v ?: 0.0) } }, Modifier.weight(1f), 1)
                NumInputField("BW", req.robBw, { v -> vm.updateLoadable { it.copy(robBw = v ?: 0.0) } }, Modifier.weight(1f), 0)
                NumInputField("LO", req.robLo, { v -> vm.updateLoadable { it.copy(robLo = v ?: 0.0) } }, Modifier.weight(1f), 1)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NumInputField("Other", req.robOther, { v -> vm.updateLoadable { it.copy(robOther = v ?: 0.0) } }, Modifier.weight(1f), 1)
                NumInputField(strings.reserveDays, req.reserveDays, { v -> vm.updateLoadable { it.copy(reserveDays = v ?: 0.0) } }, Modifier.weight(1f), 1)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Min Start ROB: HSFO ${fmt(res.reqStartRob.hsfo, 1)} | VLSFO ${fmt(res.reqStartRob.vlsfo, 1)} | MGO ${fmt(res.reqStartRob.mgo, 1)} | FW ${fmt(res.reqStartRob.fw, 1)} mt",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Multi-Port Cards (with speeds, 15 leg rates, all bunkering incl. VLSFO, BW/LO/Other, fixed/disch tonnage, LL presets, Sag, collapse/move)
        val allCollapsed = req.ports.isNotEmpty() && ui.collapsedPortIndices.size >= req.ports.size
        MaritimeCard(title = strings.voyagePorts) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { vm.toggleAllPortsCollapsed() }, modifier = Modifier.weight(1f)) {
                    Text(if (allCollapsed) strings.showAll else strings.hideAll, fontSize = 11.sp)
                }
                FilledTonalButton(onClick = { vm.addLoadablePort() }, modifier = Modifier.weight(1f)) {
                    Text(strings.addPort, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            req.ports.forEachIndexed { idx, p ->
                val pr = res.portResults.getOrNull(idx)
                val collapsed = ui.collapsedPortIndices.contains(idx)
                var ratesExpanded by remember(idx) { mutableStateOf(false) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = p.name,
                            onValueChange = { name ->
                                val list = req.ports.toMutableList()
                                list[idx] = p.copy(name = name)
                                vm.updateLoadable { it.copy(ports = list) }
                            },
                            label = { Text("Port ${'A' + (idx % 26)}", fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = { vm.togglePortCollapsed(idx) }) {
                            Text(if (collapsed) "▸" else "▾", fontSize = 12.sp)
                        }
                        if (idx > 0) {
                            OutlinedButton(onClick = { vm.moveLoadablePort(idx, -1) }) { Text("▲", fontSize = 11.sp) }
                        }
                        if (idx < req.ports.lastIndex) {
                            OutlinedButton(onClick = { vm.moveLoadablePort(idx, 1) }) { Text("▼", fontSize = 11.sp) }
                        }
                        if (req.ports.size > 2) {
                            OutlinedButton(onClick = { vm.removeLoadablePort(idx) }) { Text("✕", fontSize = 11.sp) }
                        }
                    }

                    if (collapsed) {
                        Text(
                            "${p.role.uppercase()} • Draft ${if (p.draftEnabled) "${fmt(p.maxDraft, 2)}m" else "Off"} • ROB Arr ${fmtComma(pr?.arrRob?.total, 0)} / Dep ${fmtComma(pr?.depRob?.total, 0)} mt",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        val roles = if (idx == 0) {
                            listOf("pass" to "Start", "load" to "Load", "load_fixed" to "Fixed")
                        } else {
                            listOf("load" to "Load", "load_fixed" to "Fixed", "pass" to "Pass", "disch" to "Disch")
                        }
                        SegmentedBar(
                            options = roles,
                            selectedKey = p.role,
                            onSelect = { r ->
                                val list = req.ports.toMutableList()
                                list[idx] = p.copy(role = r)
                                vm.updateLoadable { it.copy(ports = list) }
                            }
                        )

                        if (p.role == "load_fixed" || p.role == "disch") {
                            NumInputField(
                                label = if (p.role == "disch") "Disch Tonnage (0 = All)" else "Fixed Load (mt)",
                                value = p.fixedCargo,
                                onValueChange = { v ->
                                    val list = req.ports.toMutableList()
                                    list[idx] = p.copy(fixedCargo = v ?: 0.0)
                                    vm.updateLoadable { it.copy(ports = list) }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                decimals = 1
                            )
                        }

                        if (idx > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NumInputField("Dist Out (NM)", p.distOut, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(distOut = v ?: 0.0)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 0)
                                NumInputField("Speed Out (kn)", p.spdOut, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(spdOut = v ?: 0.0)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 1)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NumInputField("Dist ECA (NM)", p.distEca, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(distEca = v ?: 0.0)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 0)
                                NumInputField("Speed ECA (kn)", p.spdIn, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(spdIn = v ?: 0.0)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 1)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                NumInputField("Port Days", p.inportDays, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(inportDays = v ?: 0.0)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 1)
                                NumInputField("Bunk HSFO", p.bunkHsfo, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(bunkHsfo = v ?: 0.0)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 0)
                                NumInputField("Bunk VLSFO", p.bunkVlsfo, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(bunkVlsfo = v ?: 0.0)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 0)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NumInputField("Bunk MGO", p.bunkMgo, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(bunkMgo = v ?: 0.0)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 0)
                                NumInputField("Supply FW", p.supplyFw, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(supplyFw = v ?: 0.0)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 0)
                            }

                            // Collapsible 15-rate Leg Consumption & Ballast/LO/Other Editor
                            OutlinedButton(
                                onClick = { ratesExpanded = !ratesExpanded },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (ratesExpanded) "▾ Hide Rates, Ballast, LO & Other" else "▸ Edit Fuel/FW Rates, BW, LO & Other", fontSize = 11.sp)
                            }
                            if (ratesExpanded) {
                                val r = p.rates
                                Text("Outside ECA (mt/day)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    NumInputField("HSFO", r.outHsfo, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(outHsfo = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                    NumInputField("VLSFO", r.outVlsfo, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(outVlsfo = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                    NumInputField("MGO", r.outMgo, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(outMgo = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NumInputField("FW Cons/d", r.outFw, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(outFw = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                    NumInputField("FW Made/d", r.madeOutFw, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(madeOutFw = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                }

                                Text("Inside ECA (mt/day)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    NumInputField("HSFO", r.ecaHsfo, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(ecaHsfo = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                    NumInputField("VLSFO", r.ecaVlsfo, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(ecaVlsfo = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                    NumInputField("MGO", r.ecaMgo, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(ecaMgo = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NumInputField("FW Cons/d", r.ecaFw, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(ecaFw = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                    NumInputField("FW Made/d", r.madeEcaFw, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(madeEcaFw = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                }

                                Text("In-Port (mt/day)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    NumInputField("HSFO", r.portHsfo, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(portHsfo = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                    NumInputField("VLSFO", r.portVlsfo, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(portVlsfo = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                    NumInputField("MGO", r.portMgo, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(portMgo = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NumInputField("FW Cons/d", r.portFw, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(portFw = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                    NumInputField("FW Made/d", r.madePortFw, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(rates = r.copy(madePortFw = v ?: 0.0))
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                }

                                Text("Port Ballast / LO / Other (MT)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NumInputField("Arr BW", p.arrBw, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(arrBw = v)
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 0)
                                    NumInputField("Dep BW", p.depBw, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(depBw = v)
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 0)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NumInputField("Arr LO", p.arrLo, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(arrLo = v)
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                    NumInputField("Dep LO", p.depLo, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(depLo = v)
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NumInputField("Arr Other", p.arrOther, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(arrOther = v)
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                    NumInputField("Dep Other", p.depOther, { v ->
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(depOther = v)
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }, Modifier.weight(1f), 1)
                                }
                                OutlinedButton(
                                    onClick = { vm.resetLoadablePortBlank(idx) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("↺ Reset Port to Blank", fontSize = 11.sp)
                                }
                            }
                        }

                        // Draft Limit + Loadline Presets + Sag + DWA
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Checkbox(
                                checked = p.draftEnabled,
                                onCheckedChange = { chk ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(draftEnabled = chk)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }
                            )
                            Text("Draft / Loadline Limit", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (p.draftEnabled) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ui.vessel.llSummer?.let { ll ->
                                    OutlinedButton(onClick = {
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(maxDraft = ll, dwaMode = "seall")
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }) { Text("Sum ${fmt(ll, 2)}", fontSize = 10.sp) }
                                }
                                ui.vessel.llTropical?.let { ll ->
                                    OutlinedButton(onClick = {
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(maxDraft = ll, dwaMode = "seall")
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }) { Text("Trop ${fmt(ll, 2)}", fontSize = 10.sp) }
                                }
                                ui.vessel.llWinter?.let { ll ->
                                    OutlinedButton(onClick = {
                                        val list = req.ports.toMutableList(); list[idx] = p.copy(maxDraft = ll, dwaMode = "seall")
                                        vm.updateLoadable { it.copy(ports = list) }
                                    }) { Text("Win ${fmt(ll, 2)}", fontSize = 10.sp) }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                NumInputField("Max D (m)", p.maxDraft, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(maxDraft = v)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 2)
                                NumInputField("Density", p.dens, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(dens = v)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 4)
                                NumInputField("Sag (m)", p.sag, { v ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(sag = v ?: 0.0)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }, Modifier.weight(1f), 3)
                            }
                            SegmentedBar(
                                options = listOf("berth" to "Strict Berth", "seall" to "Sea Loadline + DWA"),
                                selectedKey = p.dwaMode,
                                onSelect = { m ->
                                    val list = req.ports.toMutableList(); list[idx] = p.copy(dwaMode = m)
                                    vm.updateLoadable { it.copy(ports = list) }
                                }
                            )
                        }

                        if (pr != null) {
                            HorizontalDivider(Modifier.padding(vertical = 2.dp))
                            Text(
                                text = "ROB Arr ${fmtComma(pr.arrRob.total, 0)} / Dep ${fmtComma(pr.depRob.total, 0)} mt • Draft ${fmt(pr.estArrDraft, 2)} → ${fmt(pr.estDepDraft, 2)} m" +
                                    if (pr.dwaM > 0.001) " • DWA +${fmt(pr.dwaM * 1000, 0)}mm" else "",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Full Cubic Capacity (Common vs Per-Hold SF, Units, Per-Hold Checkboxes & Share Table) + Margin Mode
        MaritimeCard(
            title = strings.cubicCapacity,
            trailing = {
                Switch(
                    checked = req.cubicEnabled,
                    onCheckedChange = { c -> vm.updateLoadable { it.copy(cubicEnabled = c) } }
                )
            }
        ) {
            if (req.cubicEnabled) {
                SegmentedBar(
                    options = listOf("common" to "Common SF", "perhold" to "Per-Hold SF"),
                    selectedKey = req.sfMode,
                    onSelect = { m -> vm.updateLoadable { it.copy(sfMode = m) } }
                )
                Spacer(Modifier.height(6.dp))
                SegmentedBar(
                    options = listOf("m3mt" to "m³/mt", "ft3lt" to "ft³/LT", "dens" to "Density (t/m³)"),
                    selectedKey = req.sfUnit,
                    onSelect = { u -> vm.updateLoadable { it.copy(sfUnit = u) } }
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (req.sfMode == "common") {
                        NumInputField(strings.stowageFactor, req.commonSf, { v ->
                            if (v != null && v > 0) vm.updateLoadable { it.copy(commonSf = v) }
                        }, Modifier.weight(1f), 3)
                    }
                    NumInputField("Broken Stow %", req.brokenStowPct, { v ->
                        vm.updateLoadable { it.copy(brokenStowPct = v ?: 0.0) }
                    }, Modifier.weight(1f), 1)
                }
                Spacer(Modifier.height(8.dp))
                // Per-hold toggle & share list
                res.holdRows.forEachIndexed { idx, hr ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(
                            checked = hr.enabled,
                            onCheckedChange = { chk ->
                                val list = List(ui.vessel.holds.size) { i ->
                                    if (i == idx) chk else req.holdEnabled.getOrElse(i) { true }
                                }
                                vm.updateLoadable { it.copy(holdEnabled = list) }
                            }
                        )
                        Text(hr.name, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(38.dp))
                        if (req.sfMode == "perhold") {
                            NumInputField("SF", req.holdSf.getOrElse(idx) { req.commonSf }, { v ->
                                if (v != null && v > 0) {
                                    val list = List(ui.vessel.holds.size) { i ->
                                        if (i == idx) v else req.holdSf.getOrElse(i) { req.commonSf }
                                    }
                                    vm.updateLoadable { it.copy(holdSf = list) }
                                }
                            }, Modifier.weight(1f), 3)
                        } else {
                            Text("${fmtComma(hr.capM3, 0)} m³", fontSize = 11.sp, modifier = Modifier.weight(1f))
                        }
                        Text("Max ${fmtComma(hr.maxMt, 0)}", fontSize = 11.sp)
                        Text("Share ${fmtComma(hr.shareMt, 0)}t", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SegmentedBar(
                    options = listOf("mt" to "MT", "pct" to "%"),
                    selectedKey = req.marginMode,
                    onSelect = { m -> vm.updateLoadable { it.copy(marginMode = m) } },
                    modifier = Modifier.weight(0.7f).padding(top = 6.dp)
                )
                NumInputField("${strings.safetyMargin} (${req.marginMode})", req.marginVal, { v ->
                    vm.updateLoadable { it.copy(marginVal = v ?: 0.0) }
                }, Modifier.weight(1f), 1)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun RobSummarySubScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel,
    onCopyReport: (String) -> Unit
) {
    val req = ui.loadableRequest
    val res = ui.loadableResult
    val ovCount = req.ports.sumOf { it.robOverrides.size }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        FilledTonalButton(onClick = { vm.autoFillMinStartRob() }, modifier = Modifier.weight(1f)) {
            Text(strings.autoFillMinRob, fontSize = 10.sp)
        }
        OutlinedButton(onClick = { vm.clearAllRobOverrides() }, enabled = ovCount > 0, modifier = Modifier.weight(1f)) {
            Text("${strings.resetRobEdits} ($ovCount)", fontSize = 10.sp)
        }
        OutlinedButton(onClick = { onCopyReport(vm.generateLoadableTextReport()) }, modifier = Modifier.weight(1f)) {
            Text(strings.copyLoadableReport, fontSize = 10.sp)
        }
    }

    MaritimeCard(title = "${strings.tabRob} (Arrival & Departure)") {
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(vertical = 6.dp, horizontal = 6.dp)
            ) {
                RobCell("Port / Stage", 110, true)
                RobCell("HSFO", 54, true)
                RobCell("VLSFO", 56, true)
                RobCell("MGO", 52, true)
                RobCell("FW", 50, true)
                RobCell("BW", 56, true)
                RobCell("LO", 48, true)
                RobCell("Other", 52, true)
                RobCell("Total ROB", 68, true)
                RobCell("Dens", 56, true)
                RobCell("Cargo", 72, true)
                RobCell("Disp", 74, true)
                RobCell("Draft", 56, true)
            }
            res.portResults.forEach { pr ->
                if (!pr.isStart) {
                    Row(modifier = Modifier.padding(vertical = 5.dp, horizontal = 6.dp)) {
                        RobCell("${pr.name} Arr", 110, true)
                        RobCell(fmt(pr.arrRob.hsfo, 1), 54)
                        RobCell(fmt(pr.arrRob.vlsfo, 1), 56)
                        RobCell(fmt(pr.arrRob.mgo, 1), 52)
                        RobCell(fmt(pr.arrRob.fw, 1), 50)
                        RobCell(fmt(pr.arrRob.bw, 0), 56)
                        RobCell(fmt(pr.arrRob.lo, 1), 48)
                        RobCell(fmt(pr.arrRob.other, 1), 52)
                        RobCell(fmtComma(pr.arrRob.total, 1), 68, true)
                        RobCell(fmt(pr.arrDens, 4), 56)
                        RobCell(fmtComma(pr.arrCargo, 0), 72)
                        RobCell(fmtComma(pr.arrDisp, 0), 74)
                        RobCell("${fmt(pr.estArrDraft, 2)}m", 56, true)
                    }
                    HorizontalDivider()
                }
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(vertical = 5.dp, horizontal = 6.dp)
                ) {
                    RobCell("${pr.name} Dep", 110, true)
                    RobCell(fmt(pr.depRob.hsfo, 1), 54)
                    RobCell(fmt(pr.depRob.vlsfo, 1), 56)
                    RobCell(fmt(pr.depRob.mgo, 1), 52)
                    RobCell(fmt(pr.depRob.fw, 1), 50)
                    RobCell(fmt(pr.depRob.bw, 0), 56)
                    RobCell(fmt(pr.depRob.lo, 1), 48)
                    RobCell(fmt(pr.depRob.other, 1), 52)
                    RobCell(fmtComma(pr.depRob.total, 1), 68, true)
                    RobCell(fmt(pr.depDens, 4), 56)
                    RobCell(fmtComma(pr.depCargo, 0), 72)
                    RobCell(fmtComma(pr.depDisp, 0), 74)
                    RobCell("${fmt(pr.estDepDraft, 2)}m", 56, true)
                }
                HorizontalDivider()
            }
        }
    }

    // Complete Per-Port Collapsible Inline ROB & Reverse-Calc Override Editor
    MaritimeCard(title = "Inline ROB / Draft / Disp / Cargo Overrides") {
        Text(
            "Tap any port to override Arrival or Departure ROB (HSFO, VLSFO, MGO, FW), Constant, Lightship, Density, or enter target Cargo/Disp/Draft to reverse-calculate.",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        req.ports.forEachIndexed { idx, p ->
            val ov = p.robOverrides
            var open by remember(idx) { mutableStateOf(ov.isNotEmpty()) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${p.name} (${p.role.uppercase()})${if (ov.isNotEmpty()) " • ${ov.size} edit(s)" else ""}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = { open = !open }) {
                        Text(if (open) "▾ Hide" else "▸ Edit", fontSize = 10.sp)
                    }
                }
                if (open) {
                    if (idx > 0) {
                        Text("Arrival Overrides", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NumInputField("Arr HSFO", ov["arr_hsfo"], { vm.setRobOverride(idx, "arr_hsfo", it) }, Modifier.weight(1f), 1)
                            NumInputField("Arr VLSFO", ov["arr_vlsfo"], { vm.setRobOverride(idx, "arr_vlsfo", it) }, Modifier.weight(1f), 1)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NumInputField("Arr MGO", ov["arr_mgo"], { vm.setRobOverride(idx, "arr_mgo", it) }, Modifier.weight(1f), 1)
                            NumInputField("Arr FW", ov["arr_fw"], { vm.setRobOverride(idx, "arr_fw", it) }, Modifier.weight(1f), 1)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NumInputField("Arr Const", ov["arr_const"], { vm.setRobOverride(idx, "arr_const", it) }, Modifier.weight(1f), 1)
                            NumInputField("Arr LS", ov["arr_ls"], { vm.setRobOverride(idx, "arr_ls", it) }, Modifier.weight(1f), 1)
                            NumInputField("Arr Dens", ov["arr_dens"], { vm.setRobOverride(idx, "arr_dens", it) }, Modifier.weight(1f), 4)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NumInputField("Arr Cargo", ov["arr_cargo"], { vm.setRobOverride(idx, "arr_cargo", it) }, Modifier.weight(1f), 1)
                            NumInputField("Arr Disp", ov["arr_disp"], { vm.setRobOverride(idx, "arr_disp", it) }, Modifier.weight(1f), 1)
                            NumInputField("Arr Draft", ov["arr_draft"], { vm.setRobOverride(idx, "arr_draft", it) }, Modifier.weight(1f), 2)
                        }
                        HorizontalDivider(Modifier.padding(vertical = 2.dp))
                    }
                    Text("Departure Overrides", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumInputField("Dep HSFO", ov["dep_hsfo"], { vm.setRobOverride(idx, "dep_hsfo", it) }, Modifier.weight(1f), 1)
                        NumInputField("Dep VLSFO", ov["dep_vlsfo"], { vm.setRobOverride(idx, "dep_vlsfo", it) }, Modifier.weight(1f), 1)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumInputField("Dep MGO", ov["dep_mgo"], { vm.setRobOverride(idx, "dep_mgo", it) }, Modifier.weight(1f), 1)
                        NumInputField("Dep FW", ov["dep_fw"], { vm.setRobOverride(idx, "dep_fw", it) }, Modifier.weight(1f), 1)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumInputField("Dep Const", ov["dep_const"], { vm.setRobOverride(idx, "dep_const", it) }, Modifier.weight(1f), 1)
                        NumInputField("Dep LS", ov["dep_ls"], { vm.setRobOverride(idx, "dep_ls", it) }, Modifier.weight(1f), 1)
                        NumInputField("Dep Dens", ov["dep_dens"], { vm.setRobOverride(idx, "dep_dens", it) }, Modifier.weight(1f), 4)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumInputField("Dep Cargo", ov["dep_cargo"], { vm.setRobOverride(idx, "dep_cargo", it) }, Modifier.weight(1f), 1)
                        NumInputField("Dep Disp", ov["dep_disp"], { vm.setRobOverride(idx, "dep_disp", it) }, Modifier.weight(1f), 1)
                        NumInputField("Dep Draft", ov["dep_draft"], { vm.setRobOverride(idx, "dep_draft", it) }, Modifier.weight(1f), 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun RobCell(text: String, widthDp: Int, bold: Boolean = false) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.width(widthDp.dp)
    )
}
