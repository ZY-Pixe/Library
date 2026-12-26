import { http } from "@/utils/http";
import type {
  ApiResult,
  Area,
  AreaQuery,
  Building,
  BuildingTree,
  Floor,
  FloorQuery,
  PageQuery,
  PageResult,
  Seat,
  SeatDetail,
  SeatQuery
} from "./types";

/**
 * 图书座位预约 - 楼栋接口。
 */

/** 分页查询楼栋 */
export const getBuildingPage = (params?: PageQuery) => {
  return http.get<ApiResult<PageResult<Building>>>("/api/buildings", {
    params
  });
};

/** 查询楼栋树（楼栋→楼层→区域→座位） */
export const getBuildingTree = () => {
  return http.get<ApiResult<BuildingTree[]>>("/api/buildings/tree");
};

/** 根据ID查询楼栋 */
export const getBuilding = (buildingId: number | string) => {
  return http.get<ApiResult<Building>>(`/api/buildings/${buildingId}`);
};

/** 新增楼栋 */
export const createBuilding = (data: Partial<Building>) => {
  return http.post<ApiResult<void>>("/api/buildings", { data });
};

/** 更新楼栋 */
export const updateBuilding = (
  buildingId: number | string,
  data: Partial<Building>
) => {
  return http.put<ApiResult<void>>(`/api/buildings/${buildingId}`, { data });
};

/** 删除楼栋（逻辑删除） */
export const deleteBuilding = (buildingId: number | string) => {
  return http.delete<ApiResult<void>>(`/api/buildings/${buildingId}`);
};

/**
 * 图书座位预约 - 楼层接口。
 */

/** 分页查询楼层 */
export const getFloorPage = (params?: FloorQuery) => {
  return http.get<ApiResult<PageResult<Floor>>>("/api/floors", { params });
};

/** 根据ID查询楼层 */
export const getFloor = (floorId: number | string) => {
  return http.get<ApiResult<Floor>>(`/api/floors/${floorId}`);
};

/** 新增楼层 */
export const createFloor = (data: Partial<Floor>) => {
  return http.post<ApiResult<void>>("/api/floors", { data });
};

/** 更新楼层 */
export const updateFloor = (floorId: number | string, data: Partial<Floor>) => {
  return http.put<ApiResult<void>>(`/api/floors/${floorId}`, { data });
};

/** 删除楼层（逻辑删除） */
export const deleteFloor = (floorId: number | string) => {
  return http.delete<ApiResult<void>>(`/api/floors/${floorId}`);
};

/**
 * 图书座位预约 - 区域接口。
 */

/** 分页查询区域 */
export const getAreaPage = (params?: AreaQuery) => {
  return http.get<ApiResult<PageResult<Area>>>("/api/areas", { params });
};

/** 根据ID查询区域 */
export const getArea = (areaId: number | string) => {
  return http.get<ApiResult<Area>>(`/api/areas/${areaId}`);
};

/** 新增区域 */
export const createArea = (data: Partial<Area>) => {
  return http.post<ApiResult<void>>("/api/areas", { data });
};

/** 更新区域 */
export const updateArea = (areaId: number | string, data: Partial<Area>) => {
  return http.put<ApiResult<void>>(`/api/areas/${areaId}`, { data });
};

/** 删除区域（逻辑删除） */
export const deleteArea = (areaId: number | string) => {
  return http.delete<ApiResult<void>>(`/api/areas/${areaId}`);
};

/**
 * 图书座位预约 - 座位接口。
 */

/** 分页查询座位 */
export const getSeatPage = (params?: SeatQuery) => {
  return http.get<ApiResult<PageResult<Seat>>>("/api/seats", { params });
};

/** 联表查询座位明细（含楼栋、楼层、区域名称） */
export const getSeatDetailList = (params?: SeatQuery) => {
  return http.get<ApiResult<SeatDetail[]>>("/api/seats/detail", { params });
};

/** 根据ID查询座位 */
export const getSeat = (seatId: number | string) => {
  return http.get<ApiResult<Seat>>(`/api/seats/${seatId}`);
};

/** 新增座位 */
export const createSeat = (data: Partial<Seat>) => {
  return http.post<ApiResult<void>>("/api/seats", { data });
};

/** 批量新增座位 */
export const createSeats = (data: Partial<Seat>[]) => {
  return http.post<ApiResult<void>>("/api/seats/batch", { data });
};

/** 更新座位 */
export const updateSeat = (seatId: number | string, data: Partial<Seat>) => {
  return http.put<ApiResult<void>>(`/api/seats/${seatId}`, { data });
};

/** 删除座位（逻辑删除） */
export const deleteSeat = (seatId: number | string) => {
  return http.delete<ApiResult<void>>(`/api/seats/${seatId}`);
};

/**
 * 图书座位预约 - 统计接口。
 */

/** 单个楼栋的座位分布 */
export interface BuildingStat {
  buildingId: number;
  buildingName: string;
  seatCount: number;
  availableCount: number;
}

/** 首页统计概览 */
export interface Statistics {
  buildingCount: number;
  floorCount: number;
  areaCount: number;
  seatCount: number;
  availableCount: number;
  repairingCount: number;
  disabledCount: number;
  usageRate: number;
  buildingStats: BuildingStat[];
}

/** 查询首页统计概览 */
export const getStatisticsOverview = () => {
  return http.get<ApiResult<Statistics>>("/api/statistics/overview");
};
