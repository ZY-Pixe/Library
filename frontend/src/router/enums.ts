// 菜单排序权重（rank）集中在此，方便维护。
//
// 平台规定只有 home 路由的 rank 才能为 0，其余从 1 开始。
// 当前项目保留的菜单：首页(home)、座位预约(booking)、系统管理(admin)、异常页面(error)。

const home = 0, // 首页
  error = 1, // 异常页面（403/404/500）
  booking = 2, // 座位预约
  admin = 4; // 系统管理

export { home, error, booking, admin };
