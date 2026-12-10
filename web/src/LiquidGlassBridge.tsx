import { Component, useCallback, useEffect, useState, type ReactNode } from 'react'
import { createPortal } from 'react-dom'

import { GlassLayer, GlassLens, GlassStyles, type GlassMaterial, type GlassOptics } from '@/components/liquid-glass'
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

// Optics presets using GlassLayer's documented props (identical constants to GlassCard & GlassDialog)
const CARD_OPTICS: GlassOptics = {
  bendMode: 'radial',
  borderColor: '#000000',
  borderAlpha: 0,
  borderWidth: 0.95,
  outlineColor: '#000000',
  outlineAlpha: 0,
  outlineWidth: 0.1,
  frostMix: 1,
  frostEdge: 1,
  saturation: 1.5,
  refraction: 1,
  bendDepth: 0.7,
  bendCurve: 12,
  dispersion: 0,
  magnify: 0,
  light: 0,
  cursorLight: false,
  shadow: 0,
  dark: { tintColor: '#282828', tint: 0.62, borderColor: '#ffffff', borderAlpha: 0.45, outlineColor: '#000000', outlineAlpha: 0.17 },
}

const DOCK_OPTICS: GlassOptics = {
  bendMode: 'radial',
  borderColor: '#000000',
  borderAlpha: 0.08,
  borderWidth: 0.5,
  frostMix: 0.88,
  frostEdge: 1.15,
  saturation: 1.5,
  refraction: 1,
  bendDepth: 0.7,
  bendCurve: 12,
  dispersion: 0,
  magnify: 0,
  light: 0,
  cursorLight: false,
  shadow: 0,
  dark: { tintColor: '#1a2433', tint: 0.64, borderColor: '#ffffff', borderAlpha: 0.42 },
}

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
  cursorLight: false,
  shadow: 0,
  dark: { tintColor: '#000000', tint: 0.6, borderColor: '#ffffff', borderAlpha: 0.79 },
}

type LayerHostEntry = {
  id: number
  el: HTMLElement
  material: GlassMaterial
  swell: boolean
  pull: boolean
  blur?: number
  tint?: number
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
}

const BUTTON_SELECTOR = [
  '.hdr-icon-btn',
  '.sign-pill-btn',
  '.pill-btn-navy',
  '.pill-btn-solid',
  '.pill-btn-outline',
  '.sm-btn',
  '.vm-btn',
  '.modal-btn',
].join(', ')

const SURFACE_SELECTOR = [
  '.bottom-nav-shell',
  '.density-float-card',
  '.deduct-sticky-inner',
  '.ld-hero',
  '.modal-box',
].join(', ')

const LENS_SELECTOR = [
  '.bottom-nav-inner',
  '.pill-seg',
  '.mini-mode-toggle',
].join(', ')

// Only the app's own native checkboxes (NEVER match hidden inputs inside @ui-sdk Switch/Checkbox!)
const APP_CHECKBOX_SELECTOR = '#ld_cubicEnabled, #csvHasHeader, input.ld-chk'

function isElementDisplayed(el: HTMLElement): boolean {
  if (!el.isConnected) return false
  if (el.offsetParent === null) {
    const st = getComputedStyle(el)
    if (st.display === 'none') return false
    if (st.position !== 'fixed') return false
  }
  const rect = el.getBoundingClientRect()
  return rect.width > 1 && rect.height > 1
}

function classifyButton(el: HTMLElement): { material: GlassMaterial; pull: boolean; blur?: number; tint?: number } {
  // Neutral header icon buttons sit on the top app bar -> tinted white/slate glass (crisp, zero text ghosting)
  if (el.classList.contains('hdr-icon-btn') && !el.classList.contains('amber-check')) {
    return { material: 'tinted', pull: true }
  }
  return { material: 'tinted', pull: true }
}

function classifySurface(el: HTMLElement): Omit<LayerHostEntry, 'id' | 'el'> {
  if (el.classList.contains('ld-hero')) {
    return { material: 'tinted', swell: false, pull: false }
  }
  if (el.classList.contains('modal-box')) {
    return { material: 'clear', swell: false, pull: false, blur: 10.25, tint: 0.6, optics: DIALOG_OPTICS }
  }
  if (el.classList.contains('bottom-nav-shell') || el.classList.contains('deduct-sticky-inner')) {
    return { material: 'clear', swell: false, pull: false, blur: 6, tint: 0.72, optics: DOCK_OPTICS }
  }
  return { material: 'clear', swell: false, pull: false, blur: 3, tint: 0.84, optics: CARD_OPTICS }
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
 * - Marks only visible buttons with role="tab"/"radio" (hiding display:none tabs from GlassLens bounds)
 * - Wraps bare text labels in <span class="lg-lens-lbl"> so they stay visible over [data-glass-highlight]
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
  const visibleCount = buttons.filter((b) => getComputedStyle(b).display !== 'none').length

  buttons.forEach((btn, idx) => {
    const visible = getComputedStyle(btn).display !== 'none'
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
    input.parentElement?.insertBefore(mount, input.nextSibling)
  }
  return mount
}

function sameLayers(a: LayerHostEntry[], b: LayerHostEntry[]): boolean {
  if (a.length !== b.length) return false
  for (let i = 0; i < a.length; i++) {
    if (a[i].id !== b[i].id || a[i].material !== b[i].material || a[i].swell !== b[i].swell) return false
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

  // Hook app's showToast() into the real GlassToaster
  useEffect(() => {
    document.body.classList.add('lg-toaster-ready')
    window.__LG_TOAST__ = (msg: string) => {
      const lower = String(msg || '').toLowerCase()
      if (
        lower.includes('failed') ||
        lower.includes('invalid') ||
        lower.includes('cannot') ||
        lower.includes('error') ||
        lower.includes('corrupted')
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

    // 1. Theme switch mount inside Navigation Drawer
    const swEl = document.getElementById('themeSwitchVisual')
    if (swEl) {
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
      if (el.closest('#liquidGlassRoot')) return
      if (el.closest('.lg-switch-mounted, .lg-checkbox-mount')) return
      seen.add(el)
      if (!el.hasAttribute('data-glass-host')) el.setAttribute('data-glass-host', '')
      protectButtonTextContent(el)
      const cfg = classifyButton(el)
      nextLayers.push({
        id: getHostId(el),
        el,
        material: cfg.material,
        swell: true,
        pull: cfg.pull,
        blur: cfg.blur,
        tint: cfg.tint,
      })
    })

    // 3. Collect visible GlassLens segmented controls & bottom nav dock
    const nextLenses: LensHostEntry[] = []
    document.querySelectorAll<HTMLElement>(LENS_SELECTOR).forEach((el) => {
      if (!isElementDisplayed(el)) return
      if (el.closest('#liquidGlassRoot')) return
      const activeValue = syncLensHostDom(el)
      nextLenses.push({ id: getHostId(el), el, activeValue })
    })

    // 4. Collect ONLY the app's explicit native checkboxes (never hidden inputs inside @ui-sdk controls!)
    const nextChecks: CheckboxHostEntry[] = []
    document.querySelectorAll<HTMLInputElement>(APP_CHECKBOX_SELECTOR).forEach((inp) => {
      if (inp.closest('#liquidGlassRoot, .lg-switch-mounted, .lg-checkbox-mount')) return
      const container = inp.parentElement
      if (!container || !isElementDisplayed(container)) return
      const mount = ensureCheckboxMount(inp)
      const isAmber = inp.id === 'csvHasHeader'
      nextChecks.push({
        id: getHostId(inp),
        input: inp,
        mount,
        checked: inp.checked,
        color: isAmber ? '#DDA014' : '#145B82',
        size: inp.classList.contains('ld-chk') ? 'sm' : 'md',
      })
    })

    setLayerHosts((prev) => (sameLayers(prev, nextLayers) ? prev : nextLayers))
    setLensHosts((prev) => (sameLenses(prev, nextLenses) ? prev : nextLenses))
    setCheckboxHosts((prev) => (sameChecks(prev, nextChecks) ? prev : nextChecks))
  }, [])

  // Observe DOM mutations, theme changes, resize, clicks, and input changes cleanly with rAF coalescing
  useEffect(() => {
    let rafId = 0
    const scheduleScan = () => {
      if (rafId) return
      rafId = requestAnimationFrame(() => {
        rafId = 0
        scanDom()
      })
    }

    scanDom()

    const themeObserver = new MutationObserver(() => {
      scheduleScan()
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
      for (const r of records) {
        const target = r.target
        if (!(target instanceof Element)) continue
        if (target.closest('#liquidGlassRoot, .lg-switch-mounted, .lg-checkbox-mount')) continue
        if (target.tagName === 'CANVAS' || target.tagName === 'STYLE') continue
        if (r.type === 'attributes') {
          const attr = r.attributeName || ''
          if (attr.startsWith('data-glass-')) continue
          if (attr === 'style' && target.hasAttribute('data-glass-host')) continue
          if (attr === 'class' && target.classList.contains('modal-backdrop') && target.classList.contains('open')) {
            requestAnimationFrame(() => {
              target.querySelectorAll('[data-glass-host]').forEach((el) => {
                el.dispatchEvent(new Event('glass-measure'))
              })
            })
          }
        }
        if (r.type === 'childList') {
          const onlyGlassNodes = [...r.addedNodes, ...r.removedNodes].every(
            (n) =>
              n instanceof Element &&
              (n.tagName === 'CANVAS' ||
                n.tagName === 'STYLE' ||
                n.hasAttribute('data-glass-highlight') ||
                n.classList.contains('lg-lens-lbl') ||
                n.classList.contains('lg-checkbox-mount')),
          )
          if (onlyGlassNodes) continue
        }
        scheduleScan()
        return
      }
    })
    bodyObserver.observe(document.body, {
      childList: true,
      subtree: true,
      attributes: true,
      attributeFilter: ['class', 'style', 'disabled'],
    })

    const onInteract = () => scheduleScan()
    document.addEventListener('click', onInteract, true)
    document.addEventListener('change', onInteract, true)
    window.addEventListener('resize', onInteract)

    return () => {
      if (rafId) cancelAnimationFrame(rafId)
      themeObserver.disconnect()
      bodyObserver.disconnect()
      document.removeEventListener('click', onInteract, true)
      document.removeEventListener('change', onInteract, true)
      window.removeEventListener('resize', onInteract)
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
                optics={h.optics}
              />,
              h.el,
            )}
          </PortalBoundary>
        ) : null,
      )}

      {/* Real WebGL2 GlassLens portals for Bottom Dock & all segmented pill controls */}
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

      {/* Real WebGL2 Checkbox portals for app checkboxes */}
      {checkboxHosts.map((c) =>
        c.mount.isConnected ? (
          <PortalBoundary key={c.id}>
            {createPortal(
              <span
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
