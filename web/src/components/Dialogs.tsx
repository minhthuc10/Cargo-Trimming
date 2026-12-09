import { useEffect, useState } from "react";
import { Field, FieldLabel } from "@ui-sdk/react/field";
import { HugeiconsIcon } from "@hugeicons/react";
import { Alert02Icon, BoatIcon, Bookmark01Icon, FloppyDiskIcon } from "@hugeicons/core-free-icons";
import {
  GlassButton,
  GlassSlideToConfirm,
  GlassTabs,
} from "@/components/liquid-glass";
import { Checkbox } from "@/components/liquid-glass/controls/Checkbox";
import {
  GlassDialog,
  GlassDialogClose,
  GlassDialogContent,
  GlassDialogDescription,
  GlassDialogFooter,
  GlassDialogIcon,
  GlassDialogTitle,
} from "@/components/liquid-glass/glass-dialog";
import { GlassInput } from "@/components/liquid-glass/glass-input";
import { GlassSelect } from "@/components/liquid-glass/glass-select";
import { toast } from "@/components/liquid-glass/glass-toast";
import { NumInput, StatusBanner } from "@/components/FieldWidgets";
import { analyzeAndConvertCsvLcf, extractMappedCsvRows } from "@/engine/csvMapper";
import { fmt, fmtComma, fmtSigned, num } from "@/engine/format";
import { useApp } from "@/store/AppContext";

export function AppDialogs() {
  const {
    state,
    fleet,
    savedSurveys,
    surveyCalc,
    saveSurveyOpen,
    setSaveSurveyOpen,
    saveSurveyTargetId,
    saveCurrentSurvey,
    savedSurveysOpen,
    setSavedSurveysOpen,
    loadSavedSurvey,
    deleteSavedSurvey,
    openSaveSurveyDialog,
    pendingCsv,
    setPendingCsv,
    pendingLcfConfirm,
    setPendingLcfConfirm,
    finalizeCsvImport,
    newVesselOpen,
    setNewVesselOpen,
    createNewVessel,
    deleteVesselId,
    setDeleteVesselId,
    deleteVessel,
    resetDialogOpen,
    setResetDialogOpen,
    resetAllToDefaults,
    iosInstallOpen,
    setIosInstallOpen,
  } = useApp();

  // Save Survey local form state
  const [saveMode, setSaveMode] = useState<"new" | "overwrite">("new");
  const [saveTitle, setSaveTitle] = useState("");
  const [overwriteTarget, setOverwriteTarget] = useState<string | null>(null);

  useEffect(() => {
    if (!saveSurveyOpen) return;
    const vName = (state.v_name || "Vessel").trim();
    const port = (state.v_pol || state.v_pod || "").trim();
    const stDate =
      state.surveys[2]?.date || state.surveys[1]?.date || state.surveys[0]?.date || new Date().toISOString().slice(0, 10);
    const defTitle = [vName, port, stDate].filter(Boolean).join(" • ");
    const target = saveSurveyTargetId && savedSurveys.some((r) => r.id === saveSurveyTargetId)
      ? saveSurveyTargetId
      : savedSurveys[0]?.id ?? null;
    setOverwriteTarget(target);
    const shouldOv = Boolean(saveSurveyTargetId && target);
    setSaveMode(shouldOv ? "overwrite" : "new");
    const rec = shouldOv ? savedSurveys.find((r) => r.id === target) : null;
    setSaveTitle(rec?.title || defTitle);
  }, [saveSurveyOpen, saveSurveyTargetId, savedSurveys, state.v_name, state.v_pol, state.v_pod, state.surveys]);

  // New Vessel local form state
  const [nvName, setNvName] = useState("");
  const [nvImo, setNvImo] = useState("");
  const [nvFlag, setNvFlag] = useState("Panama");
  const [nvHolds, setNvHolds] = useState<"7" | "9">("9");
  const [nvLbp, setNvLbp] = useState("285.0");
  const [nvLightship, setNvLightship] = useState("24500");
  const [nvMaxFw, setNvMaxFw] = useState("450");
  const [nvTemplate, setNvTemplate] = useState<"blank" | "sample">("sample");

  useEffect(() => {
    if (!newVesselOpen) return;
    setNvName("");
    setNvImo("");
    setNvFlag("Panama");
    setNvHolds("9");
    setNvLbp("285.0");
    setNvLightship("24500");
    setNvMaxFw("450");
    setNvTemplate("sample");
  }, [newVesselOpen]);

  // CSV Mapper derived preview
  const csvRawRows = pendingCsv
    ? extractMappedCsvRows(pendingCsv.parsed, pendingCsv.hasHeader, pendingCsv.map)
    : [];
  const csvAnalysis = pendingCsv ? analyzeAndConvertCsvLcf(csvRawRows, state.s_lbp) : null;

  const deleteTargetEntry = deleteVesselId ? fleet.vessels.find((v) => v.id === deleteVesselId) : null;

  return (
    <>
      {/* 1. Save Draft Survey Dialog */}
      <GlassDialog open={saveSurveyOpen} onOpenChange={setSaveSurveyOpen}>
        <GlassDialogContent>
          <GlassDialogIcon>
            <HugeiconsIcon icon={FloppyDiskIcon} />
          </GlassDialogIcon>
          <GlassDialogTitle>Save Draft Survey</GlassDialogTitle>
          <GlassDialogDescription>
            {state.v_name} • Cargo {Number.isFinite(surveyCalc.loadedCargo) ? `${fmtComma(surveyCalc.loadedCargo, 1)} mt` : "in progress"}
          </GlassDialogDescription>

          <div className="mt-3 flex flex-col gap-3">
            {savedSurveys.length > 0 && (
              <GlassTabs
                aria-label="Save survey mode"
                size="sm"
                options={[
                  { value: "new", label: "Save As New" },
                  { value: "overwrite", label: "Overwrite Existing" },
                ]}
                value={saveMode}
                onValueChange={(v) => {
                  setSaveMode(v);
                  if (v === "overwrite" && overwriteTarget) {
                    const r = savedSurveys.find((s) => s.id === overwriteTarget);
                    if (r) setSaveTitle(r.title);
                  }
                }}
              />
            )}

            {saveMode === "overwrite" && savedSurveys.length > 0 && (
              <GlassSelect
                label="Survey to overwrite"
                options={savedSurveys.map((r) => ({
                  value: r.id,
                  label: `${r.title}${Number.isFinite(r.cargoLoaded) ? ` (${fmtComma(r.cargoLoaded, 0)} mt)` : ""}`,
                }))}
                value={overwriteTarget}
                onValueChange={(id) => {
                  setOverwriteTarget(id);
                  const r = savedSurveys.find((s) => s.id === id);
                  if (r) setSaveTitle(r.title);
                }}
                className="w-full"
              />
            )}

            <Field>
              <FieldLabel className="mb-1 block text-xs font-semibold text-[var(--text-muted)]">
                Survey Title
              </FieldLabel>
              <GlassInput
                size="sm"
                material="tinted"
                value={saveTitle}
                onValueChange={setSaveTitle}
                placeholder="MV Sakura Queen • Port Hedland • 2026-11-26"
              />
            </Field>
          </div>

          <GlassDialogFooter>
            <GlassDialogClose>Cancel</GlassDialogClose>
            <GlassDialogClose
              variant="solid"
              onClick={() => {
                void saveCurrentSurvey(saveTitle, saveMode === "overwrite" ? overwriteTarget : null);
              }}
            >
              {saveMode === "overwrite" ? "Overwrite" : "Save Survey"}
            </GlassDialogClose>
          </GlassDialogFooter>
        </GlassDialogContent>
      </GlassDialog>

      {/* 2. Saved Draft Surveys Archive Dialog */}
      <GlassDialog open={savedSurveysOpen} onOpenChange={setSavedSurveysOpen}>
        <GlassDialogContent className="max-w-lg">
          <GlassDialogIcon>
            <HugeiconsIcon icon={Bookmark01Icon} />
          </GlassDialogIcon>
          <GlassDialogTitle>Saved Draft Surveys</GlassDialogTitle>
          <GlassDialogDescription>
            Recall, overwrite, or remove archived draft surveys.
          </GlassDialogDescription>

          <div className="mt-3 max-h-[52vh] min-h-0 overflow-y-auto flex flex-col gap-2 pr-1">
            {savedSurveys.length === 0 ? (
              <div className="rounded-xl border border-[var(--border)] bg-[var(--bg)] p-4 text-center text-xs text-[var(--text-muted)]">
                No saved draft surveys yet. Save your current survey to recall it later.
              </div>
            ) : (
              savedSurveys.map((rec) => {
                const isAct = state.activeSavedSurveyId === rec.id;
                return (
                  <div
                    key={rec.id}
                    className={`rounded-xl border p-3 ${
                      isAct ? "border-sky-500 bg-sky-500/8" : "border-[var(--border)] bg-[var(--bg)]"
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <div className="truncate text-sm font-bold text-[var(--text)]">{rec.title}</div>
                        <div className="text-[11px] text-[var(--text-muted)]">
                          {rec.vesselName || "Vessel"} • {rec.stagesDone.join(", ") || "Drafts"}
                        </div>
                      </div>
                      <div className="font-mono-num shrink-0 text-xs font-extrabold text-[var(--navy)]">
                        {Number.isFinite(rec.cargoLoaded) ? `${fmtComma(rec.cargoLoaded, 1)} mt` : "—"}
                      </div>
                    </div>
                    <div className="mt-2.5 flex flex-wrap items-center gap-2">
                      <GlassButton
                        size="sm"
                        material="tinted"
                        className="bg-sky-600 text-white"
                        onClick={() => loadSavedSurvey(rec.id)}
                      >
                        Load
                      </GlassButton>
                      <GlassButton
                        size="sm"
                        material="tinted"
                        className="bg-amber-500 text-slate-950"
                        onClick={() => {
                          setSavedSurveysOpen(false);
                          openSaveSurveyDialog(rec.id);
                        }}
                      >
                        Overwrite
                      </GlassButton>
                      <GlassButton
                        size="sm"
                        material="tinted"
                        className="bg-red-600/90 text-white"
                        onClick={() => deleteSavedSurvey(rec.id)}
                      >
                        Delete
                      </GlassButton>
                    </div>
                  </div>
                );
              })
            )}
          </div>

          <GlassDialogFooter>
            <GlassDialogClose>Close</GlassDialogClose>
            <GlassDialogClose
              variant="solid"
              onClick={() => {
                setSavedSurveysOpen(false);
                openSaveSurveyDialog(null);
              }}
            >
              Save Current
            </GlassDialogClose>
          </GlassDialogFooter>
        </GlassDialogContent>
      </GlassDialog>

      {/* 3. CSV Column Mapper Dialog */}
      <GlassDialog
        open={Boolean(pendingCsv && !pendingLcfConfirm)}
        onOpenChange={(open) => {
          if (!open) setPendingCsv(null);
        }}
      >
        <GlassDialogContent className="max-w-xl">
          <GlassDialogTitle>Import Hydrostatic CSV</GlassDialogTitle>
          <GlassDialogDescription>
            {pendingCsv
              ? `${pendingCsv.sourceLabel}: ${pendingCsv.parsed.rows.length} lines • ${pendingCsv.parsed.maxCols} columns (${pendingCsv.parsed.delimName})`
              : ""}
          </GlassDialogDescription>

          {pendingCsv && (
            <div className="mt-3 max-h-[56vh] min-h-0 overflow-y-auto flex flex-col gap-3 pr-1">
              <Checkbox
                label="First row contains column headers"
                checked={pendingCsv.hasHeader}
                theme={state.theme}
                size="sm"
                onChange={(checked) =>
                  setPendingCsv((prev) => (prev ? { ...prev, hasHeader: checked } : null))
                }
              />

              <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                {(() => {
                  const dataStart = pendingCsv.hasHeader ? 1 : 0;
                  const sampleRow = pendingCsv.parsed.rows[dataStart] || pendingCsv.parsed.rows[0] || [];
                  const colOpts = Array.from({ length: pendingCsv.parsed.maxCols }, (_, idx) => {
                    const hdr = pendingCsv.hasHeader ? pendingCsv.parsed.rows[0][idx] || `Col ${idx + 1}` : `Col ${idx + 1}`;
                    const ex = sampleRow[idx] !== undefined ? ` (${sampleRow[idx]})` : "";
                    return { value: String(idx), label: `${hdr}${ex}` };
                  });
                  const withNone = [{ value: "-1", label: "(None)" }, ...colOpts];

                  const setMapField = (key: keyof typeof pendingCsv.map, val: string | null) => {
                    if (val === null) return;
                    setPendingCsv((prev) => (prev ? { ...prev, map: { ...prev.map, [key]: Number(val) } } : null));
                  };

                  return (
                    <>
                      <GlassSelect label="Draft (m)" options={colOpts} value={String(pendingCsv.map.iDraft)} onValueChange={(v) => setMapField("iDraft", v)} className="w-full" />
                      <GlassSelect label="Displacement (mt)" options={withNone} value={String(pendingCsv.map.iDisp)} onValueChange={(v) => setMapField("iDisp", v)} className="w-full" />
                      <GlassSelect label="TPC (t/cm)" options={colOpts} value={String(pendingCsv.map.iTpc)} onValueChange={(v) => setMapField("iTpc", v)} className="w-full" />
                      <GlassSelect label="MTC (t-m/cm)" options={colOpts} value={String(pendingCsv.map.iMtc)} onValueChange={(v) => setMapField("iMtc", v)} className="w-full" />
                      <GlassSelect label="LCF (m)" options={colOpts} value={String(pendingCsv.map.iLcf)} onValueChange={(v) => setMapField("iLcf", v)} className="w-full" />
                      <GlassSelect label="Trim filter (optional)" options={withNone} value={String(pendingCsv.map.iTrim)} onValueChange={(v) => setMapField("iTrim", v)} className="w-full" />
                    </>
                  );
                })()}
              </div>

              {csvAnalysis && (
                <StatusBanner kind={csvRawRows.length >= 2 ? "info" : "error"}>
                  {csvAnalysis.note}
                </StatusBanner>
              )}
            </div>
          )}

          <GlassDialogFooter>
            <GlassDialogClose>Cancel</GlassDialogClose>
            <GlassDialogClose
              variant="solid"
              disabled={csvRawRows.length < 2}
              onClick={() => {
                if (!csvAnalysis || csvRawRows.length < 2) {
                  toast.error("Need at least 2 valid hydrostatic rows");
                  return;
                }
                if (csvAnalysis.mode === "ap_to_midship") {
                  setPendingLcfConfirm({ rawRows: csvRawRows, analysis: csvAnalysis });
                } else {
                  finalizeCsvImport(csvRawRows, csvAnalysis, false);
                }
              }}
            >
              Import Table
            </GlassDialogClose>
          </GlassDialogFooter>
        </GlassDialogContent>
      </GlassDialog>

      {/* 4. LCF Datum Confirmation Alert Dialog */}
      <GlassDialog
        alert
        open={Boolean(pendingLcfConfirm)}
        onOpenChange={(open) => {
          if (!open) setPendingLcfConfirm(null);
        }}
      >
        <GlassDialogContent>
          <GlassDialogTitle>Convert LCF to Midship?</GlassDialogTitle>
          <GlassDialogDescription>
            {pendingLcfConfirm && (() => {
              const lbp = num(state.s_lbp) > 0 ? num(state.s_lbp) : 220;
              const f0 = pendingLcfConfirm.rawRows[0].lcf;
              const f1 = pendingLcfConfirm.rawRows[pendingLcfConfirm.rawRows.length - 1].lcf;
              return `LCF values (${fmt(f0, 2)} → ${fmt(f1, 2)} m) appear measured from AP (LBP ${fmt(lbp, 1)} m). Midship (+Aft/−Fwd): ${fmtSigned(lbp / 2 - f0, 2)} → ${fmtSigned(lbp / 2 - f1, 2)} m.`;
            })()}
          </GlassDialogDescription>
          <GlassDialogFooter>
            <GlassDialogClose>Cancel</GlassDialogClose>
            <GlassDialogClose
              onClick={() => {
                if (pendingLcfConfirm) finalizeCsvImport(pendingLcfConfirm.rawRows, pendingLcfConfirm.analysis, true);
              }}
            >
              Keep From AP
            </GlassDialogClose>
            <GlassDialogClose
              variant="solid"
              onClick={() => {
                if (pendingLcfConfirm) finalizeCsvImport(pendingLcfConfirm.rawRows, pendingLcfConfirm.analysis, false);
              }}
            >
              Convert to Midship
            </GlassDialogClose>
          </GlassDialogFooter>
        </GlassDialogContent>
      </GlassDialog>

      {/* 5. Create New Vessel Dialog */}
      <GlassDialog open={newVesselOpen} onOpenChange={setNewVesselOpen}>
        <GlassDialogContent className="max-w-lg">
          <GlassDialogIcon>
            <HugeiconsIcon icon={BoatIcon} />
          </GlassDialogIcon>
          <GlassDialogTitle>Create New Vessel</GlassDialogTitle>
          <GlassDialogDescription>
            Choose a Panamax or Capesize starting configuration.
          </GlassDialogDescription>

          <div className="mt-3 max-h-[55vh] min-h-0 overflow-y-auto flex flex-col gap-3 pr-1">
            <Field>
              <FieldLabel className="mb-1 block text-xs font-semibold text-[var(--text-muted)]">Vessel Name</FieldLabel>
              <GlassInput size="sm" material="tinted" value={nvName} onValueChange={setNvName} placeholder="MV Pacific Horizon" />
            </Field>

            <div className="grid grid-cols-2 gap-3">
              <Field>
                <FieldLabel className="mb-1 block text-xs font-semibold text-[var(--text-muted)]">IMO</FieldLabel>
                <GlassInput size="sm" material="tinted" value={nvImo} onValueChange={setNvImo} placeholder="9854321" />
              </Field>
              <Field>
                <FieldLabel className="mb-1 block text-xs font-semibold text-[var(--text-muted)]">Flag</FieldLabel>
                <GlassInput size="sm" material="tinted" value={nvFlag} onValueChange={setNvFlag} placeholder="Panama" />
              </Field>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-2">
              <GlassTabs
                aria-label="New vessel hold count"
                size="sm"
                options={[
                  { value: "7", label: "7 Holds" },
                  { value: "9", label: "9 Holds" },
                ]}
                value={nvHolds}
                onValueChange={(v) => {
                  setNvHolds(v);
                  setNvLbp(v === "7" ? "220.0" : "285.0");
                  setNvLightship(v === "7" ? "12800" : "24500");
                  setNvMaxFw(v === "7" ? "350" : "450");
                }}
              />
              <GlassTabs
                aria-label="New vessel survey template"
                size="sm"
                options={[
                  { value: "sample", label: "Sample Surveys" },
                  { value: "blank", label: "Blank Surveys" },
                ]}
                value={nvTemplate}
                onValueChange={setNvTemplate}
              />
            </div>

            <div className="grid grid-cols-3 gap-2">
              <NumInput label="LBP" value={nvLbp} onChange={setNvLbp} unit="m" />
              <NumInput label="Lightship" value={nvLightship} onChange={setNvLightship} unit="mt" />
              <NumInput label="Max FW" value={nvMaxFw} onChange={setNvMaxFw} unit="m³" />
            </div>
          </div>

          <GlassDialogFooter>
            <GlassDialogClose>Cancel</GlassDialogClose>
            <GlassDialogClose
              onClick={() =>
                createNewVessel({
                  name: nvName,
                  imo: nvImo,
                  flag: nvFlag,
                  holdCount: nvHolds === "7" ? 7 : 9,
                  lbp: nvLbp,
                  lightship: nvLightship,
                  maxFwCap: nvMaxFw,
                  template: nvTemplate,
                  openEditor: true,
                })
              }
            >
              Create &amp; Edit
            </GlassDialogClose>
            <GlassDialogClose
              variant="solid"
              onClick={() =>
                createNewVessel({
                  name: nvName,
                  imo: nvImo,
                  flag: nvFlag,
                  holdCount: nvHolds === "7" ? 7 : 9,
                  lbp: nvLbp,
                  lightship: nvLightship,
                  maxFwCap: nvMaxFw,
                  template: nvTemplate,
                  openEditor: false,
                })
              }
            >
              Create Vessel
            </GlassDialogClose>
          </GlassDialogFooter>
        </GlassDialogContent>
      </GlassDialog>

      {/* 6. Delete Vessel Confirmation Alert Dialog */}
      <GlassDialog
        alert
        open={Boolean(deleteVesselId)}
        onOpenChange={(open) => {
          if (!open) setDeleteVesselId(null);
        }}
      >
        <GlassDialogContent>
          <GlassDialogIcon>
            <HugeiconsIcon icon={Alert02Icon} />
          </GlassDialogIcon>
          <GlassDialogTitle>Delete “{deleteTargetEntry?.data.vessel.v_name || "Vessel"}”?</GlassDialogTitle>
          <GlassDialogDescription>
            This vessel profile and its hydrostatic table will be removed from this device.
          </GlassDialogDescription>
          <GlassDialogFooter>
            <GlassDialogClose>Cancel</GlassDialogClose>
            <GlassDialogClose
              variant="solid"
              onClick={() => {
                if (deleteVesselId) deleteVessel(deleteVesselId);
              }}
            >
              Delete Vessel
            </GlassDialogClose>
          </GlassDialogFooter>
        </GlassDialogContent>
      </GlassDialog>

      {/* 7. Reset All to Defaults Alert Dialog with GlassSlideToConfirm */}
      <GlassDialog alert open={resetDialogOpen} onOpenChange={setResetDialogOpen}>
        <GlassDialogContent>
          <GlassDialogIcon>
            <HugeiconsIcon icon={Alert02Icon} />
          </GlassDialogIcon>
          <GlassDialogTitle>Reset All to Defaults?</GlassDialogTitle>
          <GlassDialogDescription>
            All active drafts, vessel edits, and fleet profiles will revert to the default Capesize 9-Hold preset.
          </GlassDialogDescription>

          <div className="mt-3">
            <GlassSlideToConfirm
              size="sm"
              pendingLabel="Resetting"
              successLabel="Reset Complete"
              onConfirm={resetAllToDefaults}
            >
              Slide to reset workspace
            </GlassSlideToConfirm>
          </div>

          <GlassDialogFooter>
            <GlassDialogClose>Cancel</GlassDialogClose>
          </GlassDialogFooter>
        </GlassDialogContent>
      </GlassDialog>

      {/* 8. iOS / iPadOS Offline Install Guide Dialog */}
      <GlassDialog open={iosInstallOpen} onOpenChange={setIosInstallOpen}>
        <GlassDialogContent>
          <GlassDialogTitle>Install Offline on iPhone / iPad</GlassDialogTitle>
          <GlassDialogDescription>
            Open this page in Safari, tap the Share button, then choose “Add to Home Screen” for full offline access on the bridge.
          </GlassDialogDescription>
          <GlassDialogFooter>
            <GlassDialogClose variant="solid">OK</GlassDialogClose>
          </GlassDialogFooter>
        </GlassDialogContent>
      </GlassDialog>
    </>
  );
}
