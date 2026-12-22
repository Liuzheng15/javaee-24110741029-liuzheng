package com.example.labreserve.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.dto.ReservationCreateDTO;
import com.example.labreserve.vo.ReservationVO;

public interface ReservationService {

    void create(ReservationCreateDTO dto, LoginUser operator);

    /** 只查当前用户自己的预约，userId 来自 Session，不接受前端传入 */
    Page<ReservationVO> myPage(LoginUser operator, String status, long page, long size);

    /** 详情：本人、本室负责教师或管理员可见 */
    ReservationVO detail(Long id, LoginUser operator);

    /** 学生取消：本人 + 非终态 + 开始前 2 小时 */
    void cancel(Long id, LoginUser operator);

    /** 管理端列表：管理员看全部，教师只看本室 */
    Page<ReservationVO> pageForManager(LoginUser operator, Long labId, String date,
                                       String status, String keyword, long page, long size);

    void approve(Long id, LoginUser operator);

    void reject(Long id, String reason, LoginUser operator);

    /** 强制取消：管理员或本室教师，不受 2 小时时限约束 */
    void forceCancel(Long id, String reason, LoginUser operator);
}
