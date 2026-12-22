import { Component, useCallback, useEffect, useState, type ReactNode } from 'react'
import { createPortal } from 'react-dom'

import { GlassLayer, GlassLens, GlassStyles, setGlassTempo, type GlassMaterial, type GlassOptics } from '@/components/liquid-glass'
import { COHESION, PULL } from '@/components/liquid-glass/engine'
import { Checkbox } from '@/components/liquid-glass/controls/Checkbox'
import { Switch } from '@/components/liquid-glass/controls/Switch'
import { GlassToaster, toast } from '@/components/liquid-glass/glass-toast'

declare global {
  interface Window {
    __LG_TOAST__?: (msg: string) => void
  }
}

// Per-portal error boundary so an unexpected external DOM mutation can never unmount #liquidGlassRoot
class PortalBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false }
  static getDerivedStateFromError() {
    return { failed: true }
  }
  componentDidCatch() {
    // Recover gracefully on the single affected portal
  }
  render() {
    return this.state.failed ? null : this.props.children
  }
}

/**
 * Protects a button's React-portaled <canvas> from vanilla JS `.textContent = ...` mutations
 * (e.g. #btnLdToggleAllPorts, #btnLdClearRobEdits, #btnConfirmSaveSurvey) by routing textContent
 * updates into a dedicated <span class="lg-btn-text"> sibling instead of wiping child nodes.
 */
function protectButtonTextContent(el: HTMLElement) {
  if (el.dataset.lgTextSafe) return
  el.dataset.lgTextSafe = '1'
  const desc = Object.getOwnPropertyDescriptor(Node.prototype, 'textContent')
  if (!desc?.get || !desc?.set) return
  Object.defineProperty(el, 'textContent', {
    configurable: true,
    get() {
      const span = el.querySelector<HTMLElement>(':scope > .lg-btn-text')
      return span ? span.textContent : desc.get!.call(el)
    },
    set(val: string) {
      let span = el.querySelector<HTMLElement>(':scope > .lg-btn-text')
      if (!span) {
        span = document.createElement('span')
        span.className = 'lg-btn-text'
        for (const child of Array.from(el.childNodes)) {
          if (!(child instanceof HTMLCanvasElement)) {
            el.removeChild(child)
          }
        }
        el.appendChild(span)
      }
      span.textContent = val
      el.dispatchEvent(new Event('glass-measure'))
    },
  })
}

// Stable numeric IDs for DOM hosts so React portals never remount unnecessarily
let nextHostId = 1
const hostIds = new WeakMap<Element, number>()
function getHostId(el: Element): number {
  let id = hostIds.get(el)
  if (!id) {
    id = nextHostId++
    hostIds.set(el, id)
  }
  return id
}

// Optics presets using GlassLayer's documented props (mirror: 0 avoids costly drawAround passes on phones/tablets)
const DIALOG_OPTICS: GlassOptics = {
  bendMode: 'radial',
  borderColor: '#000000',
  borderAlpha: 0.08,
  borderWidth: 0.3,
  frostMix: 0.89,
  frostEdge: 1.15,
  saturation: 1.5,
  refraction: 1,
  bendDepth: 0.7,
  bendCurve: 12,
  dispersion: 0,
  magnify: 0,
  light: 0,
  mirror: 0,
  cursorLight: false,
  shadow: 0,
  dark: { tintColor: '#000000', tint: 0.6, borderColor: '#ffffff', borderAlpha: 0.79 },
}

const HEADER_BTN_OPTICS: GlassOptics = {
  cursorLight: false,
  shadow: 0.65,
}

const BTN_OPTICS: GlassOptics = {
  cursorLight: false,
}

const DOCK_SURFACE_OPTICS: GlassOptics = {
  light: 0.55,
  cursorLight: false,
  shadow: 0.85,
}

type LayerHostEntry = {
  id: number
  el: HTMLElement
  material: GlassMaterial
  swell: boolean
  pull: boolean
  blur?: number
  tint?: number
  except?: string
  optics?: GlassOptics
}

type LensHostEntry = {
  id: number
  el: HTMLElement
  activeValue: string | null
}

type CheckboxHostEntry = {
  id: number
  input: HTMLInputElement
  mount: HTMLElement
  checked: boolean
  color: string
  size: 'sm' | 'md'
  ariaLabel: string
}

const BUTTON_SELECTOR = [
  '.hdr-icon-btn',
  '.seasonal-toggle-btn',
  '.pill-btn-navy',
  '.pill-btn-solid',
  '.pill-btn-outline',
  '.sm-btn',
  '.vm-btn',
  '.modal-btn',
  '.hc-step-btn',
  '.dp-nav-btn',
  '.dp-close-btn',
  '.ob-skip-btn',
  '.txt-act-btn',
  '.mh-step-apply',
  '.mh-lca-btn-ok',
  '.mh-lca-btn-keep',
  '.mh-lca-reset',
  '.seq-move-btn',
  '.hold-chip',
].join(', ')

const SURFACE_SELECTOR = [
  '.bottom-nav-shell',
  '.density-float-card',
  '.ld-hero',
  '.modal-box',
].join(', ')

const LENS_SELECTOR = [
  '.bottom-nav-inner',
  '.pill-seg',
  '.mini-mode-toggle',
  '.stage-bar',
  '.sv-mini-seg',
  '.hull-st-inset',
].join(', ')

// Only top-level native checkboxes (table row checkboxes inside #ld_holdTableBody stay native for 60fps scroll)
const APP_CHECKBOX_SELECTOR = '#ld_cubicEnabled, #csvHasHeader'

// Dynamic calculation output containers that never contain new glass hosts -> skip in MutationObserver
const IGNORED_MUTATION_SUBTREES = [
  '#liquidGlassRoot',
  '#seasonalEffectsContainer',
  '.lg-switch-mounted',
  '.lg-checkbox-mount',
  '#appHeader',
  '#svLedgerTop',
  '#svLedgerBottom',
  '#svPerpCardWrap',
  '#ld_robSummaryTable',
  '#ld_robFlowsTable',
  '#ld_constraintsList',
  '#ld_holdTableBody',
  '#ld_holdTableFoot',
  '#genTrimTable',
  '#lu_holdsTable',
  '#hydroTableBody',
  '#breadthTableBody',
  '#holdLcgBody',
  '#printArea',
  '#shipSvgTrim',
  '#shipSvgVessel',
].join(', ')

// Heavy data/overlay subtrees that dom-snapshot (drawDom / drawAround) should skip in O(1)
// so GlassLens taps and modal opens never walk thousands of table rows, SVGs, or animated particles.
const GLASS_SKIP_SELECTOR = [
  '#seasonalEffectsContainer',
  '#liquidGlassRoot',
  '#printArea',
  '#drawerBackdrop',
  '#drawerPanel',
  '#svLedgerTop',
  '#svLedgerBottom',
  '#svPerpCardWrap',
  '.hull-svg',
  '#ld_robSummaryTable',
  '#ld_robFlowsTable',
  '#ld_holdTableBody',
  '#ld_portsList',
  '#hydroTableBody',
  '#breadthTableBody',
  '#genTrimTable',
  '#lu_holdsTable',
  '#shipSvgTrim',
  '#shipSvgVessel',
].join(', ')

function markGlassSkipSubtrees() {
  document.querySelectorAll<Element>(GLASS_SKIP_SELECTOR).forEach((el) => {
    if (!el.hasAttribute('data-glass-skip')) {
      el.setAttribute('data-glass-skip', '')
    }
  })
}

function isElementDisplayed(el: HTMLElement): boolean {
  if (!el.isConnected) return false
  // Fast non-allocating visibility check (avoids getBoundingClientRect reflow loops)
  if (el.offsetWidth === 0 && el.offsetHeight === 0) return false
  if (el.offsetParent === null) {
    const st = getComputedStyle(el)
    if (st.display === 'none' || st.position !== 'fixed') return false
  }
  return true
}

function classifyButton(el: HTMLElement): {
  material: GlassMaterial
  swell: boolean
  pull: boolean
  optics?: GlassOptics
} {
  // CRITICAL FIX (#1): Fixed header buttons MUST use swell={false} (sets view.button=false in engine.ts)
  // so scrolling colored buttons beneath the fixed header NEVER melt into or bleed tint onto Menu/Edit!
  if (el.closest('#appHeader')) {
    return { material: 'tinted', swell: false, pull: false, optics: HEADER_BTN_OPTICS }
  }
  // Compact toolbar & list buttons: disable drag-pull & cursorLight tracking for snappy 60/120fps touch scroll
  if (el.classList.contains('sm-btn') && !el.classList.contains('sv-archive-btn')) {
    return { material: 'tinted', swell: true, pull: false, optics: BTN_OPTICS }
  }
  if (el.classList.contains('vm-btn')) {
    return { material: 'tinted', swell: true, pull: false, optics: BTN_OPTICS }
  }
  // Main CTAs & modal buttons keep full Liquid Glass swell + tactile gel feedback
  return { material: 'tinted', swell: true, pull: false, optics: BTN_OPTICS }
}

function classifySurface(el: HTMLElement): Omit<LayerHostEntry, 'id' | 'el'> {
  // Fixed scroll-over bars & scrolling focal cards use tinted WebGL2 glass:
  // zero drawDom() + zero 2-pass FBO frost blur per scroll frame -> locked 60/120fps on iPadOS!
  if (el.classList.contains('bottom-nav-shell') || el.classList.contains('density-float-card')) {
    return { material: 'tinted', swell: false, pull: false, optics: DOCK_SURFACE_OPTICS }
  }
  if (el.classList.contains('ld-hero')) {
    return { material: 'tinted', swell: false, pull: false, optics: DOCK_SURFACE_OPTICS }
  }
  if (el.classList.contains('modal-box')) {
    return {
      material: 'clear',
      swell: false,
      pull: false,
      blur: 10.25,
      tint: 0.6,
      except: '.app-header, .bottom-nav, #seasonalEffectsContainer, #liquidGlassRoot',
      optics: DIALOG_OPTICS,
    }
  }
  return { material: 'tinted', swell: false, pull: false, optics: DOCK_SURFACE_OPTICS }
}

/**
 * Ensures any bare text child nodes inside a segmented button are wrapped in <span class="lg-lens-lbl">
 * so they always sit cleanly at z-index: 20 ABOVE [data-glass-highlight].
 */
function wrapBareTextNodes(btn: HTMLButtonElement) {
  const nodes = Array.from(btn.childNodes)
  for (const node of nodes) {
    if (node.nodeType === Node.TEXT_NODE && node.textContent && node.textContent.trim().length > 0) {
      const span = document.createElement('span')
      span.className = 'lg-lens-lbl'
      span.textContent = node.textContent
      btn.replaceChild(span, node)
    }
  }
}

/**
 * Prepares a segmented bar / bottom nav container for GlassLens:
 * - Sets data-glass-host and role="tablist"/"radiogroup"
 * - Marks only visible buttons with role="tab"/"radio"
 * - Wraps bare text labels in <span class="lg-lens-lbl"> above [data-glass-highlight]
 * - Places [data-glass-highlight] inside the active button only
 */
function syncLensHostDom(root: HTMLElement): string | null {
  if (!root.hasAttribute('data-glass-host')) {
    root.setAttribute('data-glass-host', '')
  }
  const isBottomNav = root.classList.contains('bottom-nav-inner')
  const itemRole = isBottomNav ? 'tab' : 'radio'
  if (!isBottomNav && root.getAttribute('role') !== 'radiogroup') {
    root.setAttribute('role', 'radiogroup')
  }

  const buttons = Array.from(root.children).filter(
    (c): c is HTMLButtonElement => c instanceof HTMLButtonElement,
  )

  let activeValue: string | null = null
  let visibleCount = 0
  const visFlags = buttons.map((b) => {
    const v = b.offsetWidth > 0 || b.offsetHeight > 0 || getComputedStyle(b).display !== 'none'
    if (v) visibleCount++
    return v
  })

  buttons.forEach((btn, idx) => {
    const visible = visFlags[idx]
    const desiredRole = visible ? itemRole : 'presentation'
    if (btn.getAttribute('role') !== desiredRole) {
      btn.setAttribute('role', desiredRole)
    }

    if (!isBottomNav) {
      wrapBareTextNodes(btn)
    }

    const isActive = visible && btn.classList.contains('active')
    const ariaAttr = itemRole === 'tab' ? 'aria-selected' : 'aria-checked'
    const want = isActive ? 'true' : 'false'
    if (btn.getAttribute(ariaAttr) !== want) btn.setAttribute(ariaAttr, want)

    const existingHl = btn.querySelector(':scope > [data-glass-highlight]')
    if (isActive) {
      const key =
        btn.id ||
        btn.dataset.val ||
        btn.dataset.prole ||
        btn.dataset.ppreset ||
        btn.dataset.pdwa ||
        String(idx)
      activeValue = `${visibleCount}:${key}`
      if (!existingHl) {
        const hl = document.createElement('span')
        hl.setAttribute('aria-hidden', 'true')
        hl.setAttribute('data-glass-highlight', '')
        btn.insertBefore(hl, btn.firstChild)
      }
    } else if (existingHl) {
      existingHl.remove()
    }
  })

  return activeValue
}

function ensureCheckboxMount(input: HTMLInputElement): HTMLElement {
  let mount = input.nextElementSibling as HTMLElement | null
  if (!mount || !mount.classList.contains('lg-checkbox-mount')) {
    mount = document.createElement('span')
    mount.className = 'lg-checkbox-mount'
    input.classList.add('lg-chk-native-hidden')
    input.tabIndex = -1
    input.setAttribute('aria-hidden', 'true')
    input.parentElement?.insertBefore(mount, input.nextSibling)
  }
  return mount
}

let cachedWebGl2: boolean | null = null
function hasWebGl2Support(): boolean {
  if (cachedWebGl2 !== null) return cachedWebGl2
  try {
    const c = document.createElement('canvas')
    const gl = c.getContext('webgl2')
    cachedWebGl2 = Boolean(gl)
    if (gl) {
      gl.getExtension('WEBGL_lose_context')?.loseContext()
    }
  } catch {
    cachedWebGl2 = false
  }
  return cachedWebGl2
}

function sameLayers(a: LayerHostEntry[], b: LayerHostEntry[]): boolean {
  if (a.length !== b.length) return false
  for (let i = 0; i < a.length; i++) {
    if (
      a[i].id !== b[i].id ||
      a[i].material !== b[i].material ||
      a[i].swell !== b[i].swell ||
      a[i].pull !== b[i].pull ||
      a[i].blur !== b[i].blur ||
      a[i].tint !== b[i].tint ||
      a[i].except !== b[i].except ||
      a[i].optics !== b[i].optics
    ) {
      return false
    }
  }
  return true
}

function sameLenses(a: LensHostEntry[], b: LensHostEntry[]): boolean {
  if (a.length !== b.length) return false
  for (let i = 0; i < a.length; i++) {
    if (a[i].id !== b[i].id || a[i].activeValue !== b[i].activeValue) return false
  }
  return true
}

function sameChecks(a: CheckboxHostEntry[], b: CheckboxHostEntry[]): boolean {
  if (a.length !== b.length) return false
  for (let i = 0; i < a.length; i++) {
    if (a[i].id !== b[i].id || a[i].checked !== b[i].checked) return false
  }
  return true
}

export function LiquidGlassBridge() {
  const [layerHosts, setLayerHosts] = useState<LayerHostEntry[]>([])
  const [lensHosts, setLensHosts] = useState<LensHostEntry[]>([])
  const [checkboxHosts, setCheckboxHosts] = useState<CheckboxHostEntry[]>([])
  const [themeSwitchMount, setThemeSwitchMount] = useState<HTMLElement | null>(null)
  const [isDark, setIsDark] = useState<boolean>(
    () => document.documentElement.getAttribute('data-theme') === 'dark',
  )

  // Set snappy kit tempo (quick = Emil Kowalski's crisp timings), disable unused O(N^2) cohesion/pull passes, & hook showToast()
  useEffect(() => {
    setGlassTempo('quick')
    COHESION.on = false
    PULL.on = false
    markGlassSkipSubtrees()
    document.body.classList.add('lg-toaster-ready')
    window.__LG_TOAST__ = (msg: string) => {
      const lower = String(msg || '').toLowerCase()
      if (
        lower.includes('failed') ||
        lower.includes('invalid') ||
        lower.includes('cannot') ||
        lower.includes('error') ||
        lower.includes('corrupted') ||
        lower.includes('storage full')
      ) {
        toast.error(msg)
      } else if (
        lower.includes('fill required') ||
        lower.includes('keep at least') ||
        lower.includes('locked') ||
        lower.includes('enter ')
      ) {
        toast.warning(msg)
      } else if (
        lower.includes('saved') ||
        lower.includes('copied') ||
        lower.includes('imported') ||
        lower.includes('applied') ||
        lower.includes('created') ||
        lower.includes('loaded') ||
        lower.includes('pulled') ||
        lower.includes('auto-filled')
      ) {
        toast.success(msg)
      } else {
        toast(msg)
      }
    }
    return () => {
      delete window.__LG_TOAST__
      document.body.classList.remove('lg-toaster-ready')
    }
  }, [])

  const scanDom = useCallback(() => {
    const darkNow = document.documentElement.getAttribute('data-theme') === 'dark'
    setIsDark((prev) => (prev === darkNow ? prev : darkNow))
    const webgl2Ok = hasWebGl2Support()

    // 1. Theme switch mount inside Navigation Drawer (only replace CSS switch when WebGL2 is available)
    const swEl = document.getElementById('themeSwitchVisual')
    if (swEl && webgl2Ok) {
      if (!swEl.classList.contains('lg-switch-mounted')) {
        swEl.classList.add('lg-switch-mounted')
      }
      setThemeSwitchMount((prev) => (prev === swEl ? prev : swEl))
    }
    const themeRow = document.getElementById('btnTheme')
    if (themeRow && !themeRow.dataset.lgKeyBound) {
      themeRow.dataset.lgKeyBound = '1'
      themeRow.addEventListener('keydown', (e: KeyboardEvent) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault()
          themeRow.click()
        }
      })
    }

    // 2. Collect visible GlassLayer button & focal surface hosts
    const nextLayers: LayerHostEntry[] = []
    const seen = new Set<HTMLElement>()

    document.querySelectorAll<HTMLElement>(SURFACE_SELECTOR).forEach((el) => {
      if (seen.has(el) || !isElementDisplayed(el)) return
      seen.add(el)
      if (!el.hasAttribute('data-glass-host')) el.setAttribute('data-glass-host', '')
      nextLayers.push({ id: getHostId(el), el, ...classifySurface(el) })
    })

    document.querySelectorAll<HTMLElement>(BUTTON_SELECTOR).forEach((el) => {
      if (seen.has(el) || !isElementDisplayed(el)) return
      if (el.closest(LENS_SELECTOR)) return
      if (el.closest('#liquidGlassRoot, .lg-switch-mounted, .lg-checkbox-mount')) return
      // Keep tiny densely-repeating per-port & hydro/breadth-row buttons pure CSS for 60fps scroll on mobile
      if (el.closest('#ld_portsList, #hydroTableBody, #breadthTableBody')) return
      seen.add(el)
      if (!el.hasAttribute('data-glass-host')) el.setAttribute('data-glass-host', '')
      protectButtonTextContent(el)
      const cfg = classifyButton(el)
      nextLayers.push({
        id: getHostId(el),
        el,
        material: cfg.material,
        swell: cfg.swell,
        pull: cfg.pull,
        optics: cfg.optics,
      })
    })

    // 3. Collect visible GlassLens segmented controls & bottom nav dock
    const nextLenses: LensHostEntry[] = []
    document.querySelectorAll<HTMLElement>(LENS_SELECTOR).forEach((el) => {
      if (!isElementDisplayed(el)) return
      if (el.closest('#liquidGlassRoot')) return
      // Repeating per-port mini pills inside #ld_portsList stay lightweight CSS pills for smooth scrolling
      if (el.closest('#ld_portsList')) return
      const activeValue = syncLensHostDom(el)
      nextLenses.push({ id: getHostId(el), el, activeValue })
    })

    // 4. Collect visible top-level native checkboxes (only replace when WebGL2 is available)
    const nextChecks: CheckboxHostEntry[] = []
    if (webgl2Ok) {
      document.querySelectorAll<HTMLInputElement>(APP_CHECKBOX_SELECTOR).forEach((inp) => {
        if (inp.closest('#liquidGlassRoot, .lg-switch-mounted, .lg-checkbox-mount')) return
        const container = inp.parentElement
        if (!container || !isElementDisplayed(container)) return
        const mount = ensureCheckboxMount(inp)
        const isAmber = inp.id === 'csvHasHeader'
        const ariaLabel =
          inp.getAttribute('aria-label') ||
          inp.closest('label')?.textContent?.replace(/\s+/g, ' ').trim() ||
          inp.id
        nextChecks.push({
          id: getHostId(inp),
          input: inp,
          mount,
          checked: inp.checked,
          color: isAmber ? '#DDA014' : '#145B82',
          size: inp.classList.contains('ld-chk') ? 'sm' : 'md',
          ariaLabel,
        })
      })
    }

    setLayerHosts((prev) => (sameLayers(prev, nextLayers) ? prev : nextLayers))
    setLensHosts((prev) => (sameLenses(prev, nextLenses) ? prev : nextLenses))
    setCheckboxHosts((prev) => (sameChecks(prev, nextChecks) ? prev : nextChecks))
  }, [])

  // Observe ONLY structural UI transitions (tabs, modals, segmented pills, theme) — zero scroll/typing churn!
  useEffect(() => {
    let rafId = 0
    let timerId = 0
    const scheduleScan = (immediate = false) => {
      if (immediate) {
        if (timerId) {
          clearTimeout(timerId)
          timerId = 0
        }
        if (rafId) return
        rafId = requestAnimationFrame(() => {
          rafId = 0
          scanDom()
        })
        return
      }
      if (timerId || rafId) return
      timerId = window.setTimeout(() => {
        timerId = 0
        rafId = requestAnimationFrame(() => {
          rafId = 0
          scanDom()
        })
      }, 48)
    }

    scanDom()

    const themeObserver = new MutationObserver(() => {
      scheduleScan(true)
      requestAnimationFrame(() => {
        document.querySelectorAll('[data-glass-host]').forEach((el) => {
          el.dispatchEvent(new Event('glass-measure'))
        })
      })
    })
    themeObserver.observe(document.documentElement, {
      attributes: true,
      attributeFilter: ['data-theme'],
    })

    const bodyObserver = new MutationObserver((records) => {
      let needsImmediate = false
      let needsScan = false
      for (const r of records) {
        const target = r.target
        if (!(target instanceof Element)) continue
        if (target.tagName === 'CANVAS' || target.tagName === 'STYLE') continue
        // Ignore pure scroll-shadow / calculation output subtrees so scrolling & typing cause ZERO scans!
        if (target.closest(IGNORED_MUTATION_SUBTREES)) {
          // Exception: header bar visibility swap (mainHeaderBar / editVesselHeaderBar / vesselMgrHeaderBar)
          // and dynamic header action buttons (e.g. #btnSeasonalToggle in .hdr-actions)
          if (
            (target.classList.contains('header-inner') && r.attributeName === 'style') ||
            (target.classList.contains('hdr-actions') && r.type === 'childList')
          ) {
            needsImmediate = true
            needsScan = true
          }
          continue
        }
        if (r.type === 'attributes') {
          const attr = r.attributeName || ''
          if (attr.startsWith('data-glass-')) continue
          if (attr === 'style' && target.hasAttribute('data-glass-host')) continue
          if (target.classList.contains('modal-backdrop') && target.classList.contains('open')) {
            needsImmediate = true
            requestAnimationFrame(() => {
              target.querySelectorAll('[data-glass-host]').forEach((el) => {
                el.dispatchEvent(new Event('glass-measure'))
              })
            })
          }
          if (target.classList.contains('hold-chip') && target.hasAttribute('data-glass-host')) {
            requestAnimationFrame(() => {
              target.dispatchEvent(new Event('glass-measure'))
            })
          }
          if (target instanceof HTMLButtonElement && attr === 'class' && target.closest(LENS_SELECTOR)) {
            const isAct = target.classList.contains('active')
            const hasHl = Boolean(target.querySelector(':scope > [data-glass-highlight]'))
            if (isAct === hasHl) continue
          }
          if (
            target === document.body ||
            target.classList.contains('tab-panel') ||
            target.classList.contains('pill-seg-btn') ||
            target.classList.contains('stage-btn') ||
            target.classList.contains('bnav-btn') ||
            target.closest('.mini-mode-toggle, .sv-mini-seg, .hull-st-inset')
          ) {
            needsImmediate = true
          }
          needsScan = true
          continue
        }
        if (r.type === 'childList') {
          const onlyGlassNodes = [...r.addedNodes, ...r.removedNodes].every(
            (n) =>
              n instanceof Element &&
              (n.tagName === 'CANVAS' ||
                n.tagName === 'STYLE' ||
                n.hasAttribute('data-glass-highlight') ||
                n.classList.contains('lg-lens-lbl') ||
                n.classList.contains('lg-btn-text') ||
                n.classList.contains('lg-checkbox-mount')),
          )
          if (onlyGlassNodes) continue
          markGlassSkipSubtrees()
          needsScan = true
        }
      }
      if (needsScan) scheduleScan(needsImmediate)
    })
    bodyObserver.observe(document.body, {
      childList: true,
      subtree: true,
      attributes: true,
      attributeFilter: ['class', 'style', 'disabled'],
    })

    // Fast-path bubble click: immediately sync only the clicked GlassLens host (zero full-DOM scan / zero 1-frame lag on iPad)
    const onClick = (e: MouseEvent) => {
      const target = e.target
      if (!(target instanceof Element)) return
      const lensHost = target.closest<HTMLElement>(LENS_SELECTOR)
      if (lensHost && !lensHost.closest('#liquidGlassRoot, #ld_portsList')) {
        const nextVal = syncLensHostDom(lensHost)
        const hostId = getHostId(lensHost)
        setLensHosts((prev) => {
          const idx = prev.findIndex((h) => h.id === hostId)
          if (idx === -1 || prev[idx].activeValue === nextVal) return prev
          const copy = prev.slice()
          copy[idx] = { ...copy[idx], activeValue: nextVal }
          return copy
        })
        return
      }
      if (target.closest('button, [role="button"], [role="tab"], [role="radio"], label')) {
        scheduleScan(false)
      }
    }
    const onChange = (e: Event) => {
      const target = e.target
      if (target instanceof HTMLInputElement && target.type === 'checkbox') {
        scheduleScan(true)
      }
    }
    const onResize = () => scheduleScan(false)

    document.addEventListener('click', onClick, false)
    document.addEventListener('change', onChange, true)
    window.addEventListener('resize', onResize, { passive: true })

    return () => {
      if (rafId) cancelAnimationFrame(rafId)
      if (timerId) clearTimeout(timerId)
      themeObserver.disconnect()
      bodyObserver.disconnect()
      document.removeEventListener('click', onClick, false)
      document.removeEventListener('change', onChange, true)
      window.removeEventListener('resize', onResize)
    }
  }, [scanDom])

  const handleThemeSwitchChange = useCallback((next: boolean) => {
    const currentlyDark = document.documentElement.getAttribute('data-theme') === 'dark'
    if (next !== currentlyDark) {
      document.getElementById('btnTheme')?.click()
    }
  }, [])

  return (
    <>
      <GlassStyles />

      {/* Real Liquid Glass Toast stack positioned cleanly below top bar */}
      <GlassToaster
        side="top"
        align="center"
        offset={66}
        gather={false}
        maxVisible={3}
        aria-label="Notifications"
      />

      {/* Real WebGL2 GlassLayer portals for buttons & focal floating cards */}
      {layerHosts.map((h) =>
        h.el.isConnected ? (
          <PortalBoundary key={h.id}>
            {createPortal(
              <GlassLayer
                material={h.material}
                swell={h.swell}
                pull={h.pull}
                blur={h.blur}
                tint={h.tint}
                except={h.except}
                optics={h.optics}
              />,
              h.el,
            )}
          </PortalBoundary>
        ) : null,
      )}

      {/* Real WebGL2 GlassLens portals for Bottom Dock & top-level segmented pill controls */}
      {lensHosts.map((h) =>
        h.el.isConnected ? (
          <PortalBoundary key={h.id}>
            {createPortal(<GlassLens value={h.activeValue} orientation="horizontal" />, h.el)}
          </PortalBoundary>
        ) : null,
      )}

      {/* Real WebGL2 Switch portal for Night Bridge Mode in Navigation Drawer */}
      {themeSwitchMount && themeSwitchMount.isConnected ? (
        <PortalBoundary>
          {createPortal(
            <span
              ref={(el) => {
                if (!el) return
                el.querySelectorAll<HTMLElement>('button, input, [tabindex]').forEach((ctrl) => {
                  ctrl.tabIndex = -1
                })
              }}
              onClick={(e) => e.stopPropagation()}
              onPointerDown={(e) => e.stopPropagation()}
              className="inline-flex items-center"
            >
              <Switch
                label=""
                checked={isDark}
                onChange={handleThemeSwitchChange}
                size="md"
                color="#DDA014"
              />
            </span>,
            themeSwitchMount,
          )}
        </PortalBoundary>
      ) : null}

      {/* Real WebGL2 Checkbox portals for top-level app checkboxes */}
      {checkboxHosts.map((c) =>
        c.mount.isConnected ? (
          <PortalBoundary key={c.id}>
            {createPortal(
              <span
                ref={(el) => {
                  if (!el) return
                  const ctrl = el.querySelector<HTMLElement>('[role="checkbox"], button')
                  if (ctrl && c.ariaLabel) {
                    ctrl.setAttribute('aria-label', c.ariaLabel)
                  }
                }}
                onClick={(e) => {
                  e.stopPropagation()
                  e.preventDefault()
                }}
                className="inline-flex items-center"
              >
                <Checkbox
                  label=""
                  checked={c.checked}
                  size={c.size}
                  color={c.color}
                  onChange={(next) => {
                    if (c.input.checked !== next) {
                      c.input.checked = next
                      c.input.dispatchEvent(new Event('change', { bubbles: true }))
                    }
                  }}
                />
              </span>,
              c.mount,
            )}
          </PortalBoundary>
        ) : null,
      )}
    </>
  )
}
