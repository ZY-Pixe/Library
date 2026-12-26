import { admin } from "@/router/enums";
const Layout = () => import("@/layout/index.vue");

export default {
  path: "/admin",
  name: "Admin",
  component: Layout,
  redirect: "/admin/user",
  meta: {
    icon: "ep/user",
    title: "系统管理",
    rank: admin
  },
  children: [
    {
      path: "/admin/user",
      name: "AdminUser",
      component: () => import("@/views/admin/user/index.vue"),
      meta: {
        title: "用户管理",
        showLink: true,
        // 菜单级权限：图书管理员可进来只读查询用户；增删改按钮按权限码自动隐藏
        permission: "user:list"
      }
    },
    {
      path: "/admin/operation-log",
      name: "AdminOperationLog",
      component: () => import("@/views/admin/operation-log/index.vue"),
      meta: {
        title: "用户操作日志",
        showLink: true,
        // 日志只读查看：有用户查询权限的角色均可看
        permission: "user:list"
      }
    },
    {
      path: "/admin/role-permissions",
      name: "RolePermissions",
      component: () => import("@/views/admin/role-permissions/index.vue"),
      meta: { title: "角色权限", showLink: true, permission: "role:assignPermission" }
    },
    {
      path: "/work-orders",
      name: "WorkOrders",
      component: () => import("@/views/work-orders/index.vue"),
      meta: { title: "诉求工作台", showLink: true, roles: ["librarian","super_admin"] }
    }
  ]
} satisfies RouteConfigsTable;
