const Layout = () => import("@/layout/index.vue");

export default {
  path: "/space",
  name: "SpaceManagement",
  component: Layout,
  meta: { icon: "ep/grid", title: "空间管理", rank: 3 },
  children: [
    {
      path: "/booking/building",
      name: "BookingBuilding",
      component: () => import("@/views/booking/building/index.vue"),
      meta: {
        title: "楼栋管理",
        showLink: true,
        permissionsAny: ["building:add","building:edit","building:delete"]
      }
    },
    {
      path: "/booking/floor",
      name: "BookingFloor",
      component: () => import("@/views/booking/floor/index.vue"),
      meta: {
        title: "楼层管理",
        showLink: true,
        permissionsAny: ["floor:add","floor:edit","floor:delete"]
      }
    },
    {
      path: "/booking/area",
      name: "BookingArea",
      component: () => import("@/views/booking/area/index.vue"),
      meta: {
        title: "区域管理",
        showLink: true,
        permissionsAny: ["area:add","area:edit","area:delete"]
      }
    },
    {
      path: "/booking/seat",
      name: "BookingSeat",
      component: () => import("@/views/booking/seat/index.vue"),
      meta: {
        title: "座位管理",
        showLink: true,
        permissionsAny: ["seat:add","seat:edit","seat:delete"]
      }
    }
  ]
} satisfies RouteConfigsTable;
