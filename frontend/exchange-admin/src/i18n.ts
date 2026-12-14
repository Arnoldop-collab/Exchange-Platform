import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'

const resources = {
  'en-US': {
    translation: {
      appName: 'Exchange Admin',
      tagline: 'Operations console skeleton',
      phase: 'Phase M0 — no business modules yet',
    },
  },
  'zh-CN': {
    translation: {
      appName: 'Exchange 管理后台',
      tagline: '运营管理控制台骨架',
      phase: '阶段 M0 — 尚无业务模块',
    },
  },
  'zh-TW': {
    translation: {
      appName: 'Exchange 管理後台',
      tagline: '運營管理控制台骨架',
      phase: '階段 M0 — 尚無業務模組',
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
