import {
  Alert,
  Button,
  ConfigProvider,
  Form,
  Input,
  Layout,
  Select,
  Space,
  Table,
  Tabs,
  Tag,
  Typography,
  message,
  theme,
} from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { adminApi } from './api/admin'
import { errorMessage, getToken, setToken } from './api/client'
import './App.css'

const { Header, Content } = Layout

export default function App() {
  const { t, i18n } = useTranslation()
  const qc = useQueryClient()
  const [token, setTok] = useState<string | null>(getToken())
  const [email, setEmail] = useState<string | null>(null)
  const [err, setErr] = useState<string | null>(null)
  const [needTotp, setNeedTotp] = useState(false)

  useEffect(() => {
    if (!token) return
    void adminApi
      .me()
      .then((me) => setEmail(me.email))
      .catch(() => {
        setToken(null)
        setTok(null)
      })
  }, [token])

  const auditQ = useQuery({
    queryKey: ['adminAudit'],
    queryFn: () => adminApi.auditLogs(100),
    enabled: Boolean(token),
    refetchInterval: 10000,
  })
  const usersQ = useQuery({
    queryKey: ['adminUsers'],
    queryFn: () => adminApi.users(100),
    enabled: Boolean(token),
    refetchInterval: 15000,
  })
  const ordersQ = useQuery({
    queryKey: ['adminOrders'],
    queryFn: () => adminApi.orders(80),
    enabled: Boolean(token),
    refetchInterval: 10000,
  })

  const statusMut = useMutation({
    mutationFn: (p: { userId: string; status: 'ACTIVE' | 'DISABLED' }) =>
      adminApi.setUserStatus(p.userId, p.status),
    onSuccess: async () => {
      message.success('OK')
      await qc.invalidateQueries({ queryKey: ['adminUsers'] })
      await qc.invalidateQueries({ queryKey: ['adminAudit'] })
    },
    onError: (e) => message.error(errorMessage(e)),
  })

  const reconMut = useMutation({
    mutationFn: () => adminApi.runReconciliation(),
    onSuccess: async (r) => {
      message.info(`balanced=${String(r.balanced)}`)
      await qc.invalidateQueries({ queryKey: ['adminAudit'] })
    },
    onError: (e) => message.error(errorMessage(e)),
  })

  if (!token) {
    return (
      <ConfigProvider theme={{ algorithm: theme.darkAlgorithm, token: { colorPrimary: '#f0b90b' } }}>
        <div className="login-wrap">
          <Typography.Title level={3} style={{ color: '#f0b90b' }}>
            {t('appName')}
          </Typography.Title>
          <Typography.Paragraph type="secondary">{t('loginHint')}</Typography.Paragraph>
          {err ? <Alert type="error" message={err} showIcon style={{ marginBottom: 12 }} /> : null}
          <Form
            layout="vertical"
            style={{ width: 360 }}
            onFinish={async (v) => {
              setErr(null)
              try {
                const data = await adminApi.login(v.email, v.password, v.totpCode)
                setToken(data.accessToken)
                setTok(data.accessToken)
                setEmail(data.user?.email ?? v.email)
                setNeedTotp(false)
              } catch (e) {
                const msg = errorMessage(e)
                if (msg.toLowerCase().includes('totp') || msg.includes('MFA')) {
                  setNeedTotp(true)
                }
                setErr(msg)
              }
            }}
          >
            <Form.Item name="email" label={t('email')} rules={[{ required: true, type: 'email' }]}>
              <Input defaultValue="admin@local.dev" />
            </Form.Item>
            <Form.Item name="password" label={t('password')} rules={[{ required: true }]}>
              <Input.Password />
            </Form.Item>
            {needTotp ? (
              <Form.Item name="totpCode" label="TOTP" rules={[{ required: true, len: 6 }]}>
                <Input maxLength={6} />
              </Form.Item>
            ) : null}
            <Button type="primary" htmlType="submit" block>
              {t('login')}
            </Button>
          </Form>
        </div>
      </ConfigProvider>
    )
  }

  return (
    <ConfigProvider theme={{ algorithm: theme.darkAlgorithm, token: { colorPrimary: '#f0b90b' } }}>
      <Layout style={{ minHeight: '100vh' }}>
        <Header className="admin-header">
          <Typography.Title level={4} style={{ color: '#f0b90b', margin: 0 }}>
            {t('appName')}
          </Typography.Title>
          <Space>
            <Tag color="gold">LOCAL</Tag>
            <Typography.Text style={{ color: '#aaa' }}>{email}</Typography.Text>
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
            <Button
              size="small"
              onClick={() => {
                setToken(null)
                setTok(null)
                setEmail(null)
              }}
            >
              {t('logout')}
            </Button>
          </Space>
        </Header>
        <Content style={{ padding: 20 }}>
          <Space style={{ marginBottom: 12 }}>
            <Button type="primary" loading={reconMut.isPending} onClick={() => reconMut.mutate()}>
              {t('runReconcile')}
            </Button>
          </Space>
          <Tabs
            items={[
              {
                key: 'audit',
                label: t('audit'),
                children: (
                  <Table
                    size="small"
                    rowKey="id"
                    loading={auditQ.isLoading}
                    dataSource={auditQ.data ?? []}
                    pagination={{ pageSize: 20 }}
                    columns={[
                      { title: 'ID', dataIndex: 'id', width: 70 },
                      { title: t('action'), dataIndex: 'action' },
                      { title: t('resource'), dataIndex: 'resource' },
                      { title: t('result'), dataIndex: 'result' },
                      { title: t('detail'), dataIndex: 'detail', ellipsis: true },
                      { title: t('time'), dataIndex: 'createdAt', width: 200 },
                    ]}
                  />
                ),
              },
              {
                key: 'users',
                label: t('users'),
                children: (
                  <Table
                    size="small"
                    rowKey="userId"
                    loading={usersQ.isLoading}
                    dataSource={usersQ.data ?? []}
                    pagination={{ pageSize: 20 }}
                    columns={[
                      { title: t('email'), dataIndex: 'email' },
                      { title: t('displayName'), dataIndex: 'displayName' },
                      {
                        title: t('roles'),
                        dataIndex: 'roles',
                        render: (v: string[]) => (v ?? []).join(', '),
                      },
                      {
                        title: t('status'),
                        dataIndex: 'status',
                        render: (s: string) => (
                          <Tag color={s === 'ACTIVE' ? 'green' : 'red'}>{s}</Tag>
                        ),
                      },
                      {
                        title: t('actions'),
                        render: (_, r) => {
                          const id = String(r.userId)
                          const active = r.status === 'ACTIVE'
                          return (
                            <Button
                              size="small"
                              danger={active}
                              loading={statusMut.isPending}
                              onClick={() =>
                                statusMut.mutate({
                                  userId: id,
                                  status: active ? 'DISABLED' : 'ACTIVE',
                                })
                              }
                            >
                              {active ? t('disable') : t('enable')}
                            </Button>
                          )
                        },
                      },
                    ]}
                  />
                ),
              },
              {
                key: 'orders',
                label: t('orders'),
                children: (
                  <Table
                    size="small"
                    rowKey="orderId"
                    loading={ordersQ.isLoading}
                    dataSource={ordersQ.data ?? []}
                    pagination={{ pageSize: 20 }}
                    columns={[
                      { title: 'ID', dataIndex: 'orderId', width: 70 },
                      { title: 'Symbol', dataIndex: 'symbol' },
                      { title: t('side'), dataIndex: 'side' },
                      { title: t('type'), dataIndex: 'type' },
                      { title: t('status'), dataIndex: 'status' },
                      { title: t('qty'), dataIndex: 'origQty' },
                      { title: t('executed'), dataIndex: 'executedQty' },
                      { title: t('time'), dataIndex: 'createdAt', width: 200 },
                    ]}
                  />
                ),
              },
            ]}
          />
        </Content>
      </Layout>
    </ConfigProvider>
  )
}
