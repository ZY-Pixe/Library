// 模拟后端动态生成路由
//
// 当前项目的前端菜单全部由静态路由（src/router/modules/）提供，
// 后端暂未实现动态路由下发，因此这里统一返回空数组。
//
// 将来若要接入「后端下发菜单 + 前端角色权限」的方案，
// 把下面的空数组替换成真实的路由数据即可，
// 前端无需改动（见 src/router/utils.ts 的 handleAsyncRoutes）。
import { defineFakeRoute } from "vite-plugin-fake-server/client";

export default defineFakeRoute([
  {
    url: "/get-async-routes",
    method: "get",
    response: () => ({
      code: 0,
      message: "操作成功",
      data: []
    })
  }
]);
