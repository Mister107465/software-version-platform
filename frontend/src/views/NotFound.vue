<template>
  <div class="not-found">
    <div class="code">404</div>
    <h2>页面走丢了</h2>
    <p>你访问的地址不存在，可能版本页面已调整。</p>
    <el-button type="primary" round @click="$router.push('/')">回到首页</el-button>
  </div>
</template>

<style scoped>
.not-found {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  gap: 8px;
}
.code {
  font-size: 86px;
  font-weight: 800;
  color: var(--vp-primary);
  letter-spacing: 4px;
}
.not-found h2 {
  margin: 0;
}
.not-found p {
  color: var(--vp-muted);
  margin: 4px 0 18px;
}
</style>
