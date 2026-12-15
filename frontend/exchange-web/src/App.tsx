import { ConfigProvider, Spin, theme } from 'antd'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { AuthPage } from './pages/AuthPage'
import { TradePage } from './pages/TradePage'
import { useAuthStore } from './store/authStore'
import './App.css'

function App() {
  const { i18n } = useTranslation()
  const token = useAuthStore((s) => s.token)
  const hydrate = useAuthStore((s) => s.hydrate)
  const [ready, setReady] = useState(false)

  useEffect(() => {
    void hydrate().finally(() => setReady(true))
  }, [hydrate])

  return (
    <ConfigProvider
      locale={undefined}
      theme={{
        algorithm: theme.darkAlgorithm,
        token: {
          colorPrimary: '#f0b90b',
          colorBgBase: '#0b0e11',
          colorBgContainer: '#12161c',
          borderRadius: 4,
          fontFamily: "'IBM Plex Sans', 'Segoe UI', sans-serif",
        },
      }}
    >
      {!ready ? (
        <div className="boot">
          <Spin />
        </div>
      ) : token ? (
        <TradePage key={i18n.language} />
      ) : (
        <AuthPage key={i18n.language} />
      )}
    </ConfigProvider>
  )
}

export default App
