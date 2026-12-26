import { booking } from "@/router/enums";
const Layout = () => import("@/layout/index.vue");

export default {
  path: "/booking",
  name: "Booking",
  component: Layout,
  redirect: "/booking/seat-map",
  meta: {
    icon: "ep/office-building",
    title: "座位预约",
    rank: booking
  },
  children: [
    {
      path: "/engagement/messages",
      name: "EngagementMessages",
      component: () => import("@/views/engagement/index.vue"),
      meta: { title: "公告与建议", showLink: true }
    },
    {
      path: "/booking/operations",
      name: "BookingOperations",
      component: () => import("@/views/booking/operations/index.vue"),
      meta: { title: "座位服务中心", showLink: true }
    },
    {
      path: "/booking/seat-map",
      name: "BookingSeatMap",
      component: () => import("@/views/booking/seat-map/index.vue"),
      meta: {
        title: "座位图预约",
        showLink: true
      }
    },
    {
      path: "/booking/reservation",
      name: "BookingReservation",
      component: () => import("@/views/booking/reservation/index.vue"),
      meta: {
        title: "我的预约",
        showLink: true
      }
    },
    {
      path: "/booking/reservation-management",
      name: "BookingReservationManagement",
      component: () => import("@/views/booking/reservation/index.vue"),
      meta: {
        title: "全体预约管理",
        showLink: true,
        permission: "reservation:listAll"
      }
    }
  ]
} satisfies RouteConfigsTable;
