import { http } from "@/utils/http";
import type { ApiResult, PageResult, Area } from "./types";

export const reservationTabs = [
  { name: "ALL", label: "全部" },
  { name: "PENDING", label: "待履约" },
  { name: "FULFILLED", label: "已履约" },
  { name: "CANCELLED", label: "已取消" },
  { name: "VIOLATION", label: "违约" }
] as const;

export type ReservationCategory = (typeof reservationTabs)[number]["name"];

/** 预约查询条件 */
export interface ReservationQuery {
  pageNum: number;
  pageSize: number;
  seatId?: number;
  userId?: number;
  reserveDate?: string;
  period?: string;
  status?: number;
}

/** 预约记录（联表带座位与空间名称） */
export interface ReservationVO {
  reservationId: number;
  seatId: number;
  seatNo: string;
  seatCode: string;
  areaId: number;
  areaName: string;
  floorId: number;
  floorName: string;
  buildingId: number;
  buildingName: string;
  userId: number;
  username: string;
  nickname: string;
  reserveDate: string;
  period: string;
  periodName: string;
  status: number;
  statusName: string;
  checkedInAt?: string | null;
  leftUntil?: string | null;
  remark: string;
  cancelledAt: string;
  createdAt: string;
}

/** 座位图单个格子 */
export interface SeatCellVO {
  seatId: number;
  colLetter: string;
  rowNum: number;
  seatNo: string;
  seatCode: string;
  status: number;
  occupied: boolean;
  occupiedPeriods: string[];
  occupiedBy: string;
  /** 该座位当前是否可预约（上级关闭或时段不可用时为 false） */
  bookable: boolean;
  /** 不可预约的原因 */
  unavailableReason: string;
  remark: string;
}

/** 区域座位图 */
export interface SeatMapVO {
  areaId: number;
  areaName: string;
  areaType: number;
  floorId: number;
  floorName: string;
  buildingId: number;
  buildingName: string;
  /** 开放时间（继承自楼栋，楼层/区域/座位一致） */
  openTime?: string;
  /** 关闭时间（继承自楼栋，楼层/区域/座位一致） */
  closeTime?: string;
  /** 该区域当前是否关闭（楼栋或楼层关闭时区域跟着关闭） */
  closed: boolean;
  /** 关闭原因 */
  closedReason: string;
  /** 所选时段是否被开放时间覆盖 */
  periodCovered: boolean;
  periodOptions: { value:string; label:string; start:string; end:string }[];
  /** 所选时段不可用的原因 */
  periodUnavailableReason: string;
  columns: string[];
  rows: number[];
  seats: SeatCellVO[];
}

/** 创建预约入参 */
export interface ReservationCreateRequest {
  seatId: number;
  reserveDate: string;
  period?: string;
  remark?: string;
}

export const getReservationRecords = (
  params: ReservationQuery & { category: ReservationCategory },
  scope: "mine" | "all"
) => http.get<ApiResult<PageResult<ReservationVO>>>("/api/reservations/records", {
  params: { ...params, scope }
});

/** 我的预约（有效记录），scope=all 时管理员可查看全部 */
export const getReservationPage = (
  params: ReservationQuery,
  scope: "mine" | "all" = "mine"
) => {
  return http.get<ApiResult<PageResult<ReservationVO>>>("/api/reservations", {
    params: { ...params, scope }
  });
};

/** 历史记录（已取消 / 已完成 / 日期已过） */
export const getReservationHistory = (
  params: ReservationQuery,
  scope: "mine" | "all" = "mine"
) => {
  return http.get<ApiResult<PageResult<ReservationVO>>>(
    "/api/reservations/history",
    { params: { ...params, scope } }
  );
};

/** 创建预约 */
export const createReservation = (data: ReservationCreateRequest) => {
  return http.post<ApiResult<ReservationVO>>("/api/reservations", { data });
};

/** 当前用户当前生效的预约（没有则 data 为 null） */
export const getMyActiveReservation = () => {
  return http.get<ApiResult<ReservationVO | null>>(
    "/api/reservations/my-active"
  );
};

/** 取消预约 */
export const cancelReservation = (reservationId: number) => {
  return http.post<ApiResult<void>>(
    `/api/reservations/${reservationId}/cancel`
  );
};

/** 查询区域座位图（含所选日期时段的占用情况） */
export const getSeatMap = (areaId: number, date: string, period?: string) => {
  return http.get<ApiResult<SeatMapVO>>("/api/reservations/seat-map", {
    params: { areaId, date, period }
  });
};

export const getBookingAreas = (pageNum=1,pageSize=200) =>
  http.get<ApiResult<PageResult<Area>>>("/api/areas/booking-options",{params:{pageNum,pageSize}});

/** 查询某日期时段已被占用的座位ID */
export const getOccupiedSeats = (date: string, period: string) => {
  return http.get<ApiResult<number[]>>("/api/reservations/occupied-seats", {
    params: { date, period }
  });
};
