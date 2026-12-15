package com.maritime.cargotrimming.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.maritime.cargotrimming.ui.theme.MaritimeGreen
import com.maritime.cargotrimming.viewmodel.AppUiState
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel

@Composable
fun LoadableScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel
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
        // Hero Result Card
        MaritimeCard(title = strings.maxLoadableCargo) {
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
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = gov.detail,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                KeyValueRow("Sea / Port / Total", "${fmt(res.seaDays, 1)}d + ${fmt(res.inportDays, 1)}d = ${fmt(res.totalDays, 1)}d")
                KeyValueRow("Est. Dep / Arr Draft", "${fmt(res.estDepDraft, 2)} m / ${fmt(res.estArrDraft, 2)} m")
                res.cubicFillPct?.let { fill ->
                    KeyValueRow("Cubic Fill (${fmtComma(res.wCubic, 0)} mt max)", "${fmt(fill, 1)}%")
                }
                res.robWarnings.forEach { w ->
                    Spacer(Modifier.height(4.dp))
                    AlertBanner(w, isError = false)
                }
            }
        }

        // Starting ROB & Reserve
        MaritimeCard(
            title = strings.startRob,
            trailing = {
                FilledTonalButton(onClick = { vm.autoFillMinStartRob() }) {
                    Text(strings.autoFillMinRob, fontSize = 11.sp)
                }
            }
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("HSFO", req.robHsfo, { v -> vm.updateLoadable { it.copy(robHsfo = v ?: 0.0) } }, Modifier.weight(1f), 1)
                NumInputField("VLSFO", req.robVlsfo, { v -> vm.updateLoadable { it.copy(robVlsfo = v ?: 0.0) } }, Modifier.weight(1f), 1)
                NumInputField("LSMGO", req.robMgo, { v -> vm.updateLoadable { it.copy(robMgo = v ?: 0.0) } }, Modifier.weight(1f), 1)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("FW", req.robFw, { v -> vm.updateLoadable { it.copy(robFw = v ?: 0.0) } }, Modifier.weight(1f), 1)
                NumInputField("BW", req.robBw, { v -> vm.updateLoadable { it.copy(robBw = v ?: 0.0) } }, Modifier.weight(1f), 1)
                NumInputField(strings.reserveDays, req.reserveDays, { v -> vm.updateLoadable { it.copy(reserveDays = v ?: 0.0) } }, Modifier.weight(1f), 1)
            }
        }

        // Cubic Capacity & Safety Margin
        MaritimeCard(
            title = strings.cubicCapacity,
            trailing = {
                Switch(
                    checked = req.cubicEnabled,
                    onCheckedChange = { c -> vm.updateLoadable { it.copy(cubicEnabled = c) } }
                )
            }
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField(strings.stowageFactor, req.commonSf, { v ->
                    if (v != null && v > 0) vm.updateLoadable { it.copy(commonSf = v) }
                }, Modifier.weight(1f), 3)
                NumInputField("Broken Stow %", req.brokenStowPct, { v ->
                    vm.updateLoadable { it.copy(brokenStowPct = v ?: 0.0) }
                }, Modifier.weight(1f), 1)
                NumInputField(strings.safetyMargin, req.marginVal, { v ->
                    vm.updateLoadable { it.copy(marginVal = v ?: 0.0) }
                }, Modifier.weight(1f), 0)
            }
        }

        // Multi-Port Cards
        MaritimeCard(
            title = strings.voyagePorts,
            trailing = {
                FilledTonalButton(onClick = { vm.addLoadablePort() }) {
                    Text(strings.addPort, fontSize = 11.sp)
                }
            }
        ) {
            req.ports.forEachIndexed { idx, p ->
                val pr = res.portResults.getOrNull(idx)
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = p.name,
                            onValueChange = { name ->
                                val list = req.ports.toMutableList()
                                list[idx] = p.copy(name = name)
                                vm.updateLoadable { it.copy(ports = list) }
                            },
                            label = { Text("Port ${'A' + (idx % 26)}", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (req.ports.size > 2) {
                            OutlinedButton(
                                onClick = { vm.removeLoadablePort(idx) },
                                modifier = Modifier.padding(start = 6.dp)
                            ) {
                                Text("✕", fontSize = 12.sp)
                            }
                        }
                    }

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

                    if (idx > 0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NumInputField("Dist Out", p.distOut, { v ->
                                val list = req.ports.toMutableList()
                                list[idx] = p.copy(distOut = v ?: 0.0)
                                vm.updateLoadable { it.copy(ports = list) }
                            }, Modifier.weight(1f), 0)
                            NumInputField("Dist ECA", p.distEca, { v ->
                                val list = req.ports.toMutableList()
                                list[idx] = p.copy(distEca = v ?: 0.0)
                                vm.updateLoadable { it.copy(ports = list) }
                            }, Modifier.weight(1f), 0)
                            NumInputField("Port Days", p.inportDays, { v ->
                                val list = req.ports.toMutableList()
                                list[idx] = p.copy(inportDays = v ?: 0.0)
                                vm.updateLoadable { it.copy(ports = list) }
                            }, Modifier.weight(1f), 1)
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = p.draftEnabled,
                            onCheckedChange = { chk ->
                                val list = req.ports.toMutableList()
                                list[idx] = p.copy(draftEnabled = chk)
                                vm.updateLoadable { it.copy(ports = list) }
                            }
                        )
                        Text("Draft Limit", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        if (p.draftEnabled) {
                            NumInputField("Max D (m)", p.maxDraft, { v ->
                                val list = req.ports.toMutableList()
                                list[idx] = p.copy(maxDraft = v)
                                vm.updateLoadable { it.copy(ports = list) }
                            }, Modifier.weight(1f), 2)
                            NumInputField("ρ", p.dens, { v ->
                                val list = req.ports.toMutableList()
                                list[idx] = p.copy(dens = v)
                                vm.updateLoadable { it.copy(ports = list) }
                            }, Modifier.weight(1f), 3)
                        }
                    }

                    if (p.draftEnabled) {
                        SegmentedBar(
                            options = listOf("berth" to "Strict Berth", "seall" to "Sea Loadline + DWA"),
                            selectedKey = p.dwaMode,
                            onSelect = { m ->
                                val list = req.ports.toMutableList()
                                list[idx] = p.copy(dwaMode = m)
                                vm.updateLoadable { it.copy(ports = list) }
                            }
                        )
                    }

                    if (pr != null) {
                        HorizontalDivider(Modifier.padding(vertical = 2.dp))
                        Text(
                            text = "ROB Arr ${fmtComma(pr.arrRob.total, 0)} / Dep ${fmtComma(pr.depRob.total, 0)} mt • Draft ${fmt(pr.estArrDraft, 2)} → ${fmt(pr.estDepDraft, 2)} m",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
