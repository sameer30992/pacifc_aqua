import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { isFieldTarget } from '@/utils/appTarget'
import {
  APP_MODE_ADMIN,
  APP_MODE_FIELD,
  canUseAdminWeb,
  canUseFieldApp,
} from '@/utils/rbac'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { public: true },
  },
  {
    path: '/get-field-app',
    name: 'get-field-app',
    component: () => import('@/views/GetFieldAppView.vue'),
    meta: { public: true },
  },
  {
    path: '/signup',
    redirect: { name: 'login' },
  },
  {
    path: '/',
    name: 'root',
    redirect: () => {
      const auth = useAuthStore()
      if (!auth.isLoggedIn) return { name: 'login' }
      return { name: auth.homeRouteName() }
    },
  },
  {
    path: '/admin',
    component: () => import('@/layouts/AdminLayout.vue'),
    meta: { shell: 'admin' },
    children: [
      { path: '', name: 'dashboard', component: () => import('@/views/DashboardView.vue') },
      { path: 'sales', name: 'sales', component: () => import('@/views/SalesView.vue') },
      { path: 'billing', name: 'billing', component: () => import('@/views/BillingView.vue') },
      { path: 'orders', name: 'orders', component: () => import('@/views/OrdersView.vue') },
      { path: 'customers', name: 'customers', component: () => import('@/views/CustomersView.vue') },
      {
        path: 'rolling',
        name: 'rolling',
        component: () => import('@/views/RollingView.vue'),
      },
      {
        path: 'rolling/:id',
        name: 'rolling-detail',
        component: () => import('@/views/RollingDetailView.vue'),
      },
      {
        path: 'plant-trips',
        name: 'plant-trips',
        component: () => import('@/views/PlantTripsView.vue'),
      },
      { path: 'products', name: 'products', component: () => import('@/views/ProductsView.vue') },
      {
        path: 'employees',
        name: 'employees',
        component: () => import('@/views/EmployeesView.vue'),
        meta: { roles: ['SUPERADMIN', 'ADMIN', 'ACCOUNTANT'] },
      },
      {
        path: 'backups',
        name: 'backups',
        component: () => import('@/views/BackupsView.vue'),
        meta: { roles: ['SUPERADMIN', 'ADMIN'] },
      },
      {
        path: 'field-app',
        name: 'field-app',
        component: () => import('@/views/FieldAppDownloadView.vue'),
        meta: { roles: ['SUPERADMIN', 'ADMIN'] },
      },
      { path: 'profile', name: 'profile', component: () => import('@/views/ProfileView.vue') },
    ],
  },
  {
    path: '/helper',
    component: () => import('@/layouts/HelperLayout.vue'),
    meta: { shell: 'field' },
    children: [
      { path: '', redirect: { name: 'helper-home' } },
      {
        path: 'home',
        name: 'helper-home',
        component: () => import('@/views/helper/HelperHomeView.vue'),
        meta: { tab: 'home' },
      },
      {
        path: 'plant-out',
        name: 'helper-plant-out',
        component: () => import('@/views/helper/HelperPlantOutView.vue'),
        meta: { hideNav: true },
      },
      {
        path: 'plant-in',
        name: 'helper-plant-in',
        component: () => import('@/views/helper/HelperPlantInView.vue'),
        meta: { hideNav: true },
      },
      {
        path: 'visit',
        name: 'helper-visit',
        component: () => import('@/views/helper/HelperVisitView.vue'),
        meta: { hideNav: true },
      },
      {
        path: 'success',
        name: 'helper-success',
        component: () => import('@/views/helper/HelperSuccessView.vue'),
        meta: { hideNav: true },
      },
      {
        path: 'visits',
        name: 'helper-visits',
        component: () => import('@/views/helper/HelperVisitsView.vue'),
        meta: { tab: 'visits' },
      },
      {
        path: 'visits/:id',
        name: 'helper-visit-detail',
        component: () => import('@/views/helper/HelperVisitDetailView.vue'),
        meta: { hideNav: true },
      },
      {
        path: 'orders',
        name: 'helper-orders',
        component: () => import('@/views/helper/HelperOrdersView.vue'),
        meta: { tab: 'orders' },
      },
      {
        path: 'orders/new',
        name: 'helper-order-form',
        component: () => import('@/views/helper/HelperOrderFormView.vue'),
        meta: { hideNav: true },
      },
      {
        path: 'customers',
        name: 'helper-customers',
        component: () => import('@/views/helper/HelperCustomersView.vue'),
        meta: { tab: 'more' },
      },
      {
        path: 'customers/new',
        name: 'helper-customer-form',
        component: () => import('@/views/helper/HelperCustomerFormView.vue'),
        meta: { hideNav: true },
      },
      {
        path: 'products',
        name: 'helper-products',
        component: () => import('@/views/helper/HelperProductsView.vue'),
        meta: { tab: 'more' },
      },
      {
        path: 'more',
        name: 'helper-more',
        component: () => import('@/views/helper/HelperMoreView.vue'),
        meta: { tab: 'more' },
      },
      {
        path: 'profile',
        name: 'helper-profile',
        component: () => import('@/views/helper/HelperProfileView.vue'),
        meta: { hideNav: true },
      },
    ],
  },
  // Legacy admin paths → /admin/*
  { path: '/sales', redirect: '/admin/sales' },
  { path: '/billing', redirect: '/admin/billing' },
  { path: '/orders', redirect: '/admin/orders' },
  { path: '/customers', redirect: '/admin/customers' },
  { path: '/rolling', redirect: '/admin/rolling' },
  { path: '/plant-trips', redirect: '/admin/plant-trips' },
  { path: '/products', redirect: '/admin/products' },
  { path: '/employees', redirect: '/admin/employees' },
  { path: '/backups', redirect: '/admin/backups' },
  { path: '/profile', redirect: '/admin/profile' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (!auth.bootstrapped) {
    await auth.bootstrap()
  }

  if (!to.meta.public && !auth.isLoggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }

  if (to.name === 'login' && auth.isLoggedIn) {
    return { name: auth.homeRouteName() }
  }

  const shell = to.matched.find((r) => r.meta?.shell)?.meta?.shell
  if (shell === 'admin') {
    if (isFieldTarget()) {
      auth.setAppMode(APP_MODE_FIELD)
      return { name: 'helper-home' }
    }
    if (!canUseAdminWeb(auth.role)) {
      auth.setAppMode(APP_MODE_FIELD)
      return { name: 'helper-home' }
    }
    if (auth.appMode !== APP_MODE_ADMIN) auth.setAppMode(APP_MODE_ADMIN)
  }
  if (shell === 'field') {
    if (!canUseFieldApp(auth.role)) {
      if (canUseAdminWeb(auth.role)) {
        auth.setAppMode(APP_MODE_ADMIN)
        return { name: 'dashboard' }
      }
      return { name: 'login' }
    }
    if (auth.appMode !== APP_MODE_FIELD) auth.setAppMode(APP_MODE_FIELD)
  }

  const allowed = to.meta.roles
  if (allowed?.length && auth.isLoggedIn && !allowed.includes(auth.role)) {
    return { name: 'dashboard' }
  }
  return true
})

export default router
