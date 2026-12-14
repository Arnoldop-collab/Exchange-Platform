import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'

const resources = {
  'en-US': {
    translation: {
      appName: 'Exchange Platform',
      tagline: 'Local simulated exchange research terminal',
      mode: 'Mode',
      phase: 'Phase M0 — skeleton only',
    },
  },
  'zh-CN': {
    translation: {
      appName: 'Exchange Platform',
      tagline: '本地模拟交易所研究终端',
      mode: '模式',
      phase: '阶段 M0 — 仅工程骨架',
    },
  },
  'zh-TW': {
    translation: {
      appName: 'Exchange Platform',
      tagline: '本地模擬交易所研究終端',
      mode: '模式',
      phase: '階段 M0 — 僅工程骨架',
    },
  },
}

void i18n.use(initReactI18next).init({
  resources,
  lng: 'zh-CN',
  fallbackLng: 'en-US',
  interpolation: { escapeValue: false },
})

export default i18n
