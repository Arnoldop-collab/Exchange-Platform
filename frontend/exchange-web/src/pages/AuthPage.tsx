import { Alert, Button, Card, Form, Input, Select, Space, Tabs, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorCode, errorMessage } from '../api/client'
import { useAuthStore } from '../store/authStore'

export function AuthPage() {
  const { t, i18n } = useTranslation()
  const login = useAuthStore((s) => s.login)
  const register = useAuthStore((s) => s.register)
  const loading = useAuthStore((s) => s.loading)
  const [err, setErr] = useState<string | null>(null)
  const [needTotp, setNeedTotp] = useState(false)

  return (
    <div className="auth-wrap">
      <Card
        className="auth-card"
        title={
          <Space style={{ width: '100%', justifyContent: 'space-between' }}>
            <span>{t('appName')}</span>
            <Select
              size="small"
              value={i18n.language}
              style={{ width: 110 }}
              options={[
                { value: 'en-US', label: 'EN' },
                { value: 'zh-CN', label: '简中' },
                { value: 'zh-TW', label: '繁中' },
              ]}
              onChange={(lng) => void i18n.changeLanguage(lng)}
            />
          </Space>
        }
      >
        <Typography.Paragraph type="secondary">{t('authHint')}</Typography.Paragraph>
        {err ? <Alert type="error" showIcon message={err} style={{ marginBottom: 16 }} /> : null}
        <Tabs
          items={[
            {
              key: 'login',
              label: t('login'),
              children: (
                <Form
                  layout="vertical"
                  onFinish={async (v) => {
                    setErr(null)
                    try {
                      await login(v.email, v.password, v.totpCode)
                      setNeedTotp(false)
                    } catch (e) {
                      const code = errorCode(e)
                      if (code === 'MFA_REQUIRED') {
                        setNeedTotp(true)
                        setErr(t('mfaRequired'))
                      } else {
                        setErr(errorMessage(e))
                      }
                    }
                  }}
                >
                  <Form.Item name="email" label={t('email')} rules={[{ required: true, type: 'email' }]}>
                    <Input autoComplete="username" />
                  </Form.Item>
                  <Form.Item name="password" label={t('password')} rules={[{ required: true, min: 8 }]}>
                    <Input.Password autoComplete="current-password" />
                  </Form.Item>
                  {needTotp ? (
                    <Form.Item
                      name="totpCode"
                      label={t('totpCode')}
                      rules={[{ required: true, min: 6, max: 16 }]}
                      extra={t('mfaRequired')}
                    >
                      <Input autoComplete="one-time-code" placeholder="123456 or XXXX-XXXX" />
                    </Form.Item>
                  ) : null}
                  <Button type="primary" htmlType="submit" block loading={loading}>
                    {t('login')}
                  </Button>
                </Form>
              ),
            },
            {
              key: 'register',
              label: t('register'),
              children: (
                <Form
                  layout="vertical"
                  onFinish={async (v) => {
                    setErr(null)
                    try {
                      await register(v.email, v.password, v.displayName || 'Trader')
                    } catch (e) {
                      setErr(errorMessage(e))
                    }
                  }}
                >
                  <Form.Item name="displayName" label={t('displayName')}>
                    <Input />
                  </Form.Item>
                  <Form.Item name="email" label={t('email')} rules={[{ required: true, type: 'email' }]}>
                    <Input autoComplete="username" />
                  </Form.Item>
                  <Form.Item name="password" label={t('password')} rules={[{ required: true, min: 8 }]}>
                    <Input.Password autoComplete="new-password" />
                  </Form.Item>
                  <Button type="primary" htmlType="submit" block loading={loading}>
                    {t('register')}
                  </Button>
                </Form>
              ),
            },
          ]}
        />
      </Card>
    </div>
  )
}
