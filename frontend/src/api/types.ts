/**
 * 与后端 Result / 实体对应的类型定义。
 *
 * <p>后端返回结构：{@code { code: number, message: string, data: T }}</p>
 */

/** 后端统一响应结构 */
export interface ApiResult<T = unknown> {
  /** 业务状态码，200 表示成功 */
  code: number;
  /** 提示信息 */
  message: string;
  /** 业务数据 */
  data: T;
}

/**
 * MyBatis-Plus 分页结构。
 *
 * <p>对应后端 {@code com.baomidou.mybatisplus.core.metadata.IPage}</p>
 */
export interface PageResult<T> {
  /** 当前页码 */
  current: number;
  /** 总页数 */
  pages: number;
  /** 每页条数 */
  size: number;
  /** 总记录数 */
  total: number;
  /** 当前页数据 */
  records: T[];
}

/** 分页查询入参 */
export interface PageQuery {
  /** 页码，从 1 开始 */
  pageNum?: number;
  /** 每页条数 */
  pageSize?: number;
  /** 关键字（名称/编码模糊匹配） */
  keyword?: string;
  /** 状态筛选 */
  status?: number;
}

/** 楼层查询条件 */
export interface FloorQuery extends PageQuery {
  /** 所属楼栋ID */
  buildingId?: number;
}

/** 区域查询条件 */
export interface AreaQuery extends PageQuery {
  /** 所属楼层ID */
  floorId?: number;
  /** 区域类型 */
  areaType?: number;
}

/** 座位查询条件 */
export interface SeatQuery extends PageQuery {
  /** 所属区域ID */
  areaId?: number;
  /** 列字母 */
  colLetter?: string;
  /** 行号 */
  rowNum?: number;
  /** 座位编号 */
  seatNo?: string;
}

/** 楼栋（开放 / 闭馆时间只在楼栋维护） */
export interface Building {
  buildingId: number;
  buildingCode: string;
  buildingName: string;
  address?: string;
  /** 开放时间，格式 HH:mm:ss */
  openTime?: string;
  /** 关闭时间，格式 HH:mm:ss */
  closeTime?: string;
  /** 状态：1=开放 0=停用 */
  status: number;
  sort: number;
  createdAt: string;
  updatedAt: string;
}

/** 楼层 */
export interface Floor {
  floorId: number;
  buildingId: number;
  floorCode: string;
  floorName: string;
  status: number;
  /** 开放时间（继承自所属楼栋） */
  openTime?: string;
  /** 关闭时间（继承自所属楼栋） */
  closeTime?: string;
  /** 有效状态：1=开放 0=关闭（楼栋停用时本楼层跟着关闭） */
  effectiveStatus?: number;
  /** 关闭原因 */
  closedReason?: string;
  sort: number;
  createdAt: string;
  updatedAt: string;
}

/** 区域 */
export interface Area {
  areaId: number;
  floorId: number;
  areaCode: string;
  areaName: string;
  /** 类型：1=自习区 2=阅览区 3=电子阅览区 4=研讨室 */
  areaType: number;
  planImage?: string;
  status: number;
  /** 开放时间（继承自所属楼栋） */
  openTime?: string;
  /** 关闭时间（继承自所属楼栋） */
  closeTime?: string;
  /** 有效状态：1=开放 0=关闭（楼栋或楼层停用时本区域跟着关闭） */
  effectiveStatus?: number;
  /** 关闭原因 */
  closedReason?: string;
  sort: number;
  createdAt: string;
  updatedAt: string;
}

/** 座位 */
export interface Seat {
  seatId: number;
  areaId: number;
  colLetter: string;
  rowNum: number;
  seatNo: string;
  seatCode: string;
  /** 状态：1=可用 2=维修 3=停用 */
  status: number;
  /** 开放时间（继承自所属楼栋） */
  openTime?: string;
  /** 关闭时间（继承自所属楼栋） */
  closeTime?: string;
  /** 有效状态：1=开放 0=关闭 */
  effectiveStatus?: number;
  /** 关闭原因 */
  closedReason?: string;
  remark?: string;
  createdAt: string;
  updatedAt: string;
}

/** 座位明细（含楼栋、楼层、区域名称） */
export interface SeatDetail {
  seatId: number;
  areaId: number;
  areaName?: string;
  areaCode?: string;
  floorId?: number;
  floorName?: string;
  buildingId?: number;
  buildingName?: string;
  colLetter: string;
  rowNum: number;
  seatNo: string;
  seatCode: string;
  status: number;
  /** 开放时间（继承自所属楼栋） */
  openTime?: string;
  /** 关闭时间（继承自所属楼栋） */
  closeTime?: string;
  /** 有效状态：1=开放 0=关闭 */
  effectiveStatus?: number;
  /** 关闭原因 */
  closedReason?: string;
  remark?: string;
  updatedAt: string;
}

/** 楼层树节点 */
export interface FloorTree {
  floorId: number;
  floorCode: string;
  floorName: string;
  status: number;
  /** 开放时间（继承自楼栋） */
  openTime?: string;
  /** 关闭时间（继承自楼栋） */
  closeTime?: string;
  /** 有效状态：1=开放 0=关闭（楼栋停用时本楼层跟着关闭） */
  effectiveStatus?: number;
  /** 关闭原因 */
  closedReason?: string;
  areas: AreaTree[];
}

/** 区域树节点 */
export interface AreaTree {
  areaId: number;
  areaCode: string;
  areaName: string;
  areaType: number;
  status: number;
  /** 开放时间（继承自楼栋） */
  openTime?: string;
  /** 关闭时间（继承自楼栋） */
  closeTime?: string;
  /** 有效状态：1=开放 0=关闭 */
  effectiveStatus?: number;
  /** 关闭原因 */
  closedReason?: string;
  seats: SeatDetail[];
}

/** 楼栋树节点 */
export interface BuildingTree {
  buildingId: number;
  buildingCode: string;
  buildingName: string;
  address?: string;
  status: number;
  /** 开放时间（唯一来源，楼层 / 区域 / 座位均继承它） */
  openTime?: string;
  /** 关闭时间（唯一来源，楼层 / 区域 / 座位均继承它） */
  closeTime?: string;
  floors: FloorTree[];
}
