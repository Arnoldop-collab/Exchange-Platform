import { ConfigProvider, Layout, Select, Typography, theme } from 'antd'
import { useTranslation } from 'react-i18next'
import './App.css'

const { Header, Content } = Layout

function App() {
  const { t, i18n } = useTranslation()

  return (
    <ConfigProvider theme={{ algorithm: theme.defaultAlgorithm, token: { colorPrimary: '#1677ff' } }}>
      <Layout style={{ minHeight: '100vh' }}>
        <Header style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', background: '#001529' }}>
          <Typography.Title level={4} style={{ color: '#fff', margin: 0 }}>
            {t('appName')}
          </Typography.Title>
          <Select
            value={i18n.language}
            style={{ width: 120 }}
            options={[
              { value: 'en-US', label: 'English' },
              { value: 'zh-CN', label: '简体中文' },
              { value: 'zh-TW', label: '繁體中文' },
            ]}
            onChange={(lng) => void i18n.changeLanguage(lng)}
          />
        </Header>
        <Content style={{ padding: 48 }}>
          <Typography.Title level={2}>{t('tagline')}</Typography.Title>
          <Typography.Paragraph>{t('phase')}</Typography.Paragraph>
        </Content>
      </Layout>
    </ConfigProvider>
  )
}

export default App
