import { ConfigProvider, Layout, Select, Space, Typography, theme } from 'antd'
import { useTranslation } from 'react-i18next'
import './App.css'

const { Header, Content } = Layout

function App() {
  const { t, i18n } = useTranslation()

  return (
    <ConfigProvider
      theme={{
        algorithm: theme.darkAlgorithm,
        token: { colorPrimary: '#f0b90b', borderRadius: 4 },
      }}
    >
      <Layout style={{ minHeight: '100vh' }}>
        <Header style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
          <Typography.Title level={4} style={{ color: '#f0b90b', margin: 0 }}>
            {t('appName')}
          </Typography.Title>
          <Space>
            <Typography.Text style={{ color: '#aaa' }}>{t('mode')}: LOCAL</Typography.Text>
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
          </Space>
        </Header>
        <Content style={{ padding: 48 }}>
          <Typography.Title level={2}>{t('tagline')}</Typography.Title>
          <Typography.Paragraph>{t('phase')}</Typography.Paragraph>
          <Typography.Paragraph type="secondary">
            Trading UI, charts, and live order flows will be connected after M0 review.
          </Typography.Paragraph>
        </Content>
      </Layout>
    </ConfigProvider>
  )
}

export default App
