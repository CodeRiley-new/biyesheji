package com.example.elderhealthexam.service;

import com.example.elderhealthexam.vo.DashboardVO;

/**
 * 统计看板服务。
 */
public interface DashboardService {

    /**
     * 获取首页统计数据。
     *
     * <p>按当前登录角色返回相应范围的数据：管理员看全量，医生看与自己相关的，
     * 老人/家属看自己名下的。</p>
     */
    DashboardVO getDashboard();
}
