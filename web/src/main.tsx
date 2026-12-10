import './styles/app.css'

import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'

import { LiquidGlassBridge } from './LiquidGlassBridge'

function mountLiquidGlass() {
  const el = document.getElementById('liquidGlassRoot')
  if (!el) return
  const root = createRoot(el)
  root.render(
    <StrictMode>
      <LiquidGlassBridge />
    </StrictMode>,
  )
}

if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', mountLiquidGlass, { once: true })
} else {
  mountLiquidGlass()
}
