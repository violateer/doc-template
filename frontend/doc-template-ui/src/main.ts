import { createApp } from 'vue';
import { createRouter, createWebHistory } from 'vue-router';
import App from './App.vue';
import TemplatesView from './views/TemplatesView.vue';
import RecordsView from './views/RecordsView.vue';
import DictsView from './views/DictsView.vue';
import AiImportsView from './views/AiImportsView.vue';
import './style.css';

/**
 * 页面地址不带 `#`：`/doc-template/templates`、`/doc-template/generate-records`。
 *
 * <p>深链接（直接打开或刷新某个页面）由服务端回落：`/doc-template/**` 下找不到的文件
 * 一律返回 `index.html`，静态资源除外。若把这套产物放到别的静态服务器上，
 * 需要自己配同样的回落规则。</p>
 */
const router = createRouter({
  history: createWebHistory('/doc-template/'),
  routes: [
    { path: '/', redirect: '/templates' },
    {
      path: '/templates',
      component: TemplatesView,
      meta: { title: '模板管理', desc: '模板信息、文件版本与数据块在同一弹窗内维护' }
    },
    {
      path: '/generate-records',
      component: RecordsView,
      meta: { title: '生成记录', desc: '查看每次模拟生成的参数、结果文件与失败原因' }
    },
    {
      path: '/dicts',
      component: DictsView,
      meta: { title: '数据字典', desc: '维护枚举值到显示名的映射，供 dict 转换器使用' }
    },
    {
      path: '/ai-imports',
      component: AiImportsView,
      meta: { title: 'AI 导入', desc: '上传填好的文档，后台分析成模板与数据块' }
    },
    // 兜底：地址少了尾斜杠（`/doc-template`）或指向已不存在的页面时回到模板管理，不留在空白页
    { path: '/:pathMatch(.*)*', redirect: (to) => ({ path: '/templates', query: to.query }) }
  ]
});

router.afterEach((to) => {
  const title = (to.meta.title as string) ?? 'Vio Doc Template';
  document.title = `${title} · Vio Doc Template`;
});

createApp(App).use(router).mount('#app');
