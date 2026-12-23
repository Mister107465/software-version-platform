<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()

const modules = [
  { icon: 'Box', title: '版本管理', desc: '软件、版本草稿、审核、发布、弃用、召回全生命周期，版本号与通道清晰可查。', color: '#1f6feb' },
  { icon: 'Files', title: '依赖分发', desc: '依赖包与版本坐标化维护，支持语义化范围解析、传递依赖、冲突检测与安全下载。', color: '#0e9f8e' },
  { icon: 'Lock', title: '用户权限', desc: 'JWT 登录、RBAC 角色权限、数据归属校验与关键操作审计，游客只读、各角色边界清楚。', color: '#7c5cfc' },
  { icon: 'Monitor', title: '实例配置与启动', desc: '云端实例锁定依赖、校验配置、启动预检，生成启动清单与命令模板供外部启动器使用。', color: '#e07b1a' },
  { icon: 'Document', title: '日志诊断', desc: '上传外部启动日志，规则引擎定位 Java 版本、缺失依赖、冲突、内存等问题并给出建议。', color: '#d6456b' }
]

const steps = [
  { no: '01', title: '发布版本', desc: '发布者上传制品、声明依赖，提交审核。' },
  { no: '02', title: '审核分发', desc: '审核员通过后发布，平台提供哈希校验与预签名下载。' },
  { no: '03', title: '锁定实例', desc: '用户选择版本创建实例，自动解析并锁定依赖清单。' },
  { no: '04', title: '预检编排', desc: '合并配置生成启动清单与参考命令，导出交给外部工具。' },
  { no: '05', title: '日志诊断', desc: '回传启动日志，快速定位依赖或配置问题。' }
]
</script>

<template>
  <div class="home">
    <section class="hero">
      <div class="hero-inner">
        <div class="hero-copy">
          <div class="eyebrow">SOFTWARE VERSION & DEPENDENCY DISTRIBUTION</div>
          <h1>让每一份软件版本<br /><span>可发布、可追溯、可校验</span></h1>
          <p>
            云帆版本站是一个纯网页的软件版本管理与依赖分发平台。像启动器一样管理版本与依赖，
            但一切都在浏览器里完成：发布版本、解析依赖、锁定实例、生成启动方案、诊断日志。
          </p>
          <div class="hero-actions">
            <el-button type="primary" size="large" round @click="router.push('/softwares')">
              浏览软件版本 <el-icon class="el-icon--right"><Right /></el-icon>
            </el-button>
            <el-button size="large" round @click="router.push('/dependencies')">查看依赖库</el-button>
            <el-button v-if="auth.isLoggedIn" size="large" round plain @click="router.push('/instances')">进入我的实例</el-button>
            <el-button v-else size="large" round plain @click="router.push('/login')">登录体验</el-button>
          </div>
          <div class="hero-tags">
            <span>Spring Boot 3</span>
            <span>Vue 3</span>
            <span>RBAC</span>
            <span>依赖解析</span>
            <span>SHA-256 校验</span>
          </div>
        </div>
        <div class="hero-art" aria-hidden="true">
          <div class="orbit orbit-1"></div>
          <div class="orbit orbit-2"></div>
          <div class="art-card card-a">
            <div class="card-head"><span class="dot blue"></span> software_version</div>
            <div class="pill-row"><span class="pill stable">STABLE</span><span class="ver">v1.2.0</span></div>
            <div class="line"></div>
            <div class="line short"></div>
          </div>
          <div class="art-card card-b">
            <div class="card-head"><span class="dot teal"></span> dependency graph</div>
            <div class="dep-row"><span>core-lib</span><b>^1.2.0 → 1.3.0</b></div>
            <div class="dep-row"><span>ui-kit</span><b>1.1.0</b></div>
            <div class="dep-row"><span>audio-pack</span><b>可选</b></div>
          </div>
          <div class="art-card card-c">
            <div class="card-head"><span class="dot amber"></span> launch precheck</div>
            <div class="ok-row"><el-icon><CircleCheckFilled /></el-icon> 版本状态可启动</div>
            <div class="ok-row"><el-icon><CircleCheckFilled /></el-icon> 依赖闭包完整</div>
            <div class="ok-row"><el-icon><CircleCheckFilled /></el-icon> 文件哈希一致</div>
          </div>
        </div>
      </div>
    </section>

    <section class="section page-container">
      <div class="section-head">
        <h2>四大模块，一条完整链路</h2>
        <p>从版本发布到日志诊断，覆盖软件版本分发的主要环节。</p>
      </div>
      <div class="module-grid">
        <div v-for="m in modules" :key="m.title" class="vp-card module-card">
          <div class="module-icon" :style="{ background: m.color + '14', color: m.color }">
            <el-icon :size="24"><component :is="m.icon" /></el-icon>
          </div>
          <h3>{{ m.title }}</h3>
          <p>{{ m.desc }}</p>
        </div>
      </div>
    </section>

    <section class="section steps-section">
      <div class="page-container">
        <div class="section-head">
          <h2>使用流程</h2>
          <p>网页只做版本、依赖与启动方案的编排，不接触本机文件与进程。</p>
        </div>
        <div class="steps">
          <div v-for="(s, idx) in steps" :key="s.no" class="step">
            <div class="step-no">{{ s.no }}</div>
            <div>
              <h4>{{ s.title }}</h4>
              <p>{{ s.desc }}</p>
            </div>
            <el-icon v-if="idx < steps.length - 1" class="step-arrow"><Right /></el-icon>
          </div>
        </div>
      </div>
    </section>

    <section class="section page-container">
      <div class="vp-card cta">
        <div>
          <h3>开始管理你的第一个实例</h3>
          <p>演示账号、启动步骤和接口文档都写在项目 README 里，一条命令即可在本地跑起来。</p>
        </div>
        <div class="cta-actions">
          <el-button type="primary" round size="large" @click="router.push(auth.isLoggedIn ? '/instances' : '/login')">
            {{ auth.isLoggedIn ? '进入我的实例' : '登录 / 注册' }}
          </el-button>
          <el-button round size="large" @click="router.push('/register')">注册普通用户</el-button>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.hero {
  background:
    radial-gradient(900px 420px at 82% 10%, rgba(19, 184, 166, 0.18), transparent 65%),
    radial-gradient(800px 460px at 8% 20%, rgba(31, 111, 235, 0.16), transparent 62%),
    linear-gradient(180deg, #f8fbff 0%, #f4f7fb 100%);
  border-bottom: 1px solid var(--vp-border);
  overflow: hidden;
}
.hero-inner {
  width: min(1200px, calc(100% - 48px));
  margin: 0 auto;
  min-height: 520px;
  display: flex;
  align-items: center;
  gap: 40px;
  padding: 46px 0 56px;
}
.hero-copy {
  flex: 1.05;
  min-width: 0;
}
.eyebrow {
  display: inline-block;
  font-size: 11.5px;
  font-weight: 700;
  letter-spacing: 1.8px;
  color: var(--vp-primary);
  background: #e8f1ff;
  border: 1px solid #cfe0ff;
  border-radius: 999px;
  padding: 6px 12px;
  margin-bottom: 20px;
}
.hero h1 {
  font-size: 46px;
  line-height: 1.22;
  margin: 0 0 18px;
  letter-spacing: 0.5px;
  color: #0d1b2f;
}
.hero h1 span {
  background: linear-gradient(90deg, #1f6feb, #0e9f8e);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}
.hero p {
  color: #4a5d77;
  font-size: 15.5px;
  line-height: 1.9;
  max-width: 580px;
  margin: 0 0 26px;
}
.hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 22px;
}
.hero-actions .el-button + .el-button {
  margin-left: 0;
}
.hero-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.hero-tags span {
  font-size: 12px;
  color: #52657f;
  background: rgba(255, 255, 255, 0.8);
  border: 1px solid var(--vp-border);
  border-radius: 7px;
  padding: 4px 9px;
}
.hero-art {
  position: relative;
  width: 480px;
  height: 400px;
  flex-shrink: 0;
}
.orbit {
  position: absolute;
  border-radius: 50%;
  border: 1px dashed rgba(31, 111, 235, 0.22);
}
.orbit-1 {
  width: 380px;
  height: 380px;
  left: 50px;
  top: 10px;
}
.orbit-2 {
  width: 280px;
  height: 280px;
  left: 100px;
  top: 60px;
  border-color: rgba(19, 184, 166, 0.28);
}
.art-card {
  position: absolute;
  background: rgba(255, 255, 255, 0.95);
  border: 1px solid var(--vp-border);
  border-radius: 16px;
  box-shadow: 0 18px 44px rgba(16, 33, 58, 0.13);
  padding: 15px 17px;
  backdrop-filter: blur(6px);
}
.card-a {
  top: 28px;
  left: 62px;
  width: 240px;
  transform: rotate(-3deg);
}
.card-b {
  top: 142px;
  right: 12px;
  width: 280px;
  transform: rotate(2deg);
}
.card-c {
  bottom: 16px;
  left: 30px;
  width: 238px;
  transform: rotate(-1deg);
}
.card-head {
  display: flex;
  align-items: center;
  gap: 7px;
  font-family: "Cascadia Code", Consolas, monospace;
  font-size: 11.5px;
  color: #64748b;
  margin-bottom: 11px;
}
.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.dot.blue { background: #1f6feb; }
.dot.teal { background: #13b8a6; }
.dot.amber { background: #f59e0b; }
.pill-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.pill {
  font-size: 11px;
  font-weight: 700;
  padding: 3px 9px;
  border-radius: 999px;
}
.pill.stable {
  color: #0e8a7a;
  background: #dff7f3;
}
.ver {
  font-weight: 700;
  font-size: 17px;
  color: #0d1b2f;
}
.line {
  height: 7px;
  border-radius: 4px;
  background: #edf2f9;
  margin-top: 8px;
}
.line.short {
  width: 62%;
}
.dep-row {
  display: flex;
  justify-content: space-between;
  font-size: 12.5px;
  padding: 6px 0;
  border-bottom: 1px dashed #e8eef6;
}
.dep-row:last-child {
  border-bottom: none;
}
.dep-row span {
  color: #445672;
  font-family: "Cascadia Code", Consolas, monospace;
}
.dep-row b {
  color: #0e8a7a;
  font-weight: 600;
}
.ok-row {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 12.5px;
  color: #33445e;
  padding: 4px 0;
}
.ok-row .el-icon {
  color: #13b8a6;
  font-size: 15px;
}
.section {
  padding: 52px 0 8px;
}
.section-head {
  text-align: center;
  margin-bottom: 30px;
}
.section-head h2 {
  font-size: 28px;
  margin: 0 0 8px;
}
.section-head p {
  color: var(--vp-muted);
  margin: 0;
  font-size: 14.5px;
}
.module-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(230px, 1fr));
  gap: 18px;
}
.module-card {
  padding: 24px 22px;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}
.module-card:hover {
  transform: translateY(-4px);
  box-shadow: 0 18px 38px rgba(16, 33, 58, 0.1);
}
.module-icon {
  width: 48px;
  height: 48px;
  border-radius: 13px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 14px;
}
.module-card h3 {
  margin: 0 0 8px;
  font-size: 17px;
}
.module-card p {
  margin: 0;
  color: #5b6d86;
  font-size: 13.5px;
  line-height: 1.8;
}
.steps-section {
  padding: 56px 0;
}
.steps {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 14px;
}
.step {
  position: relative;
  background: #fff;
  border: 1px solid var(--vp-border);
  border-radius: 13px;
  padding: 18px 16px;
  display: flex;
  gap: 12px;
  align-items: flex-start;
}
.step-no {
  font-size: 12px;
  font-weight: 800;
  color: var(--vp-primary);
  background: #eaf2ff;
  border-radius: 8px;
  padding: 5px 7px;
  flex-shrink: 0;
}
.step h4 {
  margin: 1px 0 4px;
  font-size: 15px;
}
.step p {
  margin: 0;
  color: #5b6d86;
  font-size: 12.8px;
  line-height: 1.7;
}
.step-arrow {
  position: absolute;
  right: -16px;
  top: 50%;
  transform: translateY(-50%);
  color: #b7c5d8;
  z-index: 2;
  display: none;
}
.cta {
  padding: 30px 34px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
  background:
    radial-gradient(500px 200px at 100% 0%, rgba(19, 184, 166, 0.16), transparent 70%),
    #fff;
  margin-bottom: 40px;
}
.cta h3 {
  margin: 0 0 6px;
  font-size: 21px;
}
.cta p {
  margin: 0;
  color: var(--vp-muted);
  font-size: 14px;
}
.cta-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.cta-actions .el-button + .el-button {
  margin-left: 0;
}
@media (max-width: 980px) {
  .hero-art {
    display: none;
  }
  .hero h1 {
    font-size: 36px;
  }
}
@media (max-width: 640px) {
  .hero-inner {
    width: calc(100% - 32px);
    padding-top: 34px;
  }
  .hero h1 {
    font-size: 30px;
  }
}
</style>

