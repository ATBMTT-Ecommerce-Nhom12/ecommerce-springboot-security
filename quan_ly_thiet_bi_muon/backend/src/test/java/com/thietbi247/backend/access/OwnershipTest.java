package com.thietbi247.backend.access;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.request.ReturnDeviceRequest;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.service.ApprovalService;
import com.thietbi247.backend.service.HistoryService;
import com.thietbi247.backend.service.PermissionService;
import com.thietbi247.backend.service.RequestBorrowService;
import com.thietbi247.backend.service.ReturnDeviceService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql("/access-fixtures.sql")
@WithMockUser(username = "alice", roles = "EMPLOYEE")
class OwnershipTest {
    private static final String API = "/api/admin/";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate sql;
    @Autowired EntityManager entities;
    @Autowired RequestBorrowService borrows;
    @Autowired ReturnDeviceService returns;
    @Autowired ApprovalService approvals;
    @Autowired HistoryService histories;
    @Autowired PermissionService permissions;

    private void flush() {
        entities.flush();
        entities.clear();
    }

    private int count(String query) {
        return sql.queryForObject(query, Integer.class);
    }

    @Test
    void personalCollectionsUseCurrentAccount() throws Exception {
        for (String path : new String[]{"history/myInfo", "history/my-request-borrow", "request_borrow/myInfo"}) {
            mvc.perform(get(API + path)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[*].user.id", contains("ua", "ua")));
        }
        mvc.perform(get(API + "request_borrow/not-returned"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[*].id", contains("ba")));
        mvc.perform(get(API + "employee/myinfo"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value("ua"));
    }

    @Test
    void readAndDeleteOnlyOwnNotifications() throws Exception {
        mvc.perform(get(API + "notification/unread-count")).andExpect(jsonPath("$.data.count").value(1));
        mvc.perform(get(API + "notification/myinfo")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].id", contains("na")));
        flush();
        mvc.perform(get(API + "notification/unread-count")).andExpect(jsonPath("$.data.count").value(0));
        mvc.perform(delete(API + "notification/na")).andExpect(status().isOk());
        flush();
        assertThat(count("select count(*) from notification where id='na'")).isZero();
        assertThat(count("select count(*) from notification where id='nb' and is_read=false")).isOne();
        assertThat(count("select count(*) from approval")).isEqualTo(4);
    }

    @Test
    void ownerCreatesBorrowWithLinkedRecords() throws Exception {
        String dueDate = java.time.LocalDateTime.now().plusDays(3)
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
        mvc.perform(post(API + "request_borrow").contentType(APPLICATION_JSON).content("""
                {"device_id":"d1","borrowReason":"Classroom","dueDate":"%s"}""".formatted(dueDate)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.user.id").value("ua"));
        flush();
        assertThat(count("""
                select count(*) from request_borrow b join approval a on b.id=a.request_borrow_id
                join history h on h.approval_id=a.id and h.request_borrow_id=b.id
                where b.borrow_reason='Classroom' and a.status='PENDING'
                and b.user_id='ua' and a.user_id='ua' and h.user_id='ua'
                """)).isOne();
    }

    @Test
    void ownerCancelsOnlyOwnPendingBorrow() throws Exception {
        mvc.perform(delete(API + "request_borrow/pa")).andExpect(status().isOk());
        flush();
        assertThat(count("select count(*) from request_borrow where id='pa'")).isZero();
        assertThat(count("select count(*) from approval where id='apa'")).isZero();
        assertThat(count("select count(*) from history where id='hpa'")).isZero();
        assertThat(count("select count(*) from request_borrow")).isEqualTo(3);
        assertThat(count("select count(*) from history where id='hpb'")).isOne();
        assertThat(count("select count(*) from device")).isOne();
    }

    @Test
    void decidedBorrowCannotBeCancelled() throws Exception {
        mvc.perform(delete(API + "request_borrow/ba")).andExpect(status().isConflict());
        flush();
        assertThat(count("select count(*) from request_borrow")).isEqualTo(4);
        assertThat(count("select count(*) from notification")).isEqualTo(2);
    }

    @Test
    @WithMockUser(username = "manager", roles = "ADMIN")
    void bulkCancellationPreservesDecisionsAndHistory() throws Exception {
        mvc.perform(delete(API + "request_borrow")).andExpect(status().isOk());
        flush();
        assertThat(count("select count(*) from request_borrow")).isEqualTo(2);
        assertThat(count("select count(*) from approval where status='APPROVED'")).isEqualTo(2);
        assertThat(count("select count(*) from history where id in ('ha','hb')")).isEqualTo(2);
        assertThat(count("select count(*) from notification")).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"return_device", "error_report"})
    void approvedOwnerCreatesOnlyOneRecord(String path) throws Exception {
        String body = """
                {"requestBorrow_id":"ba","description":"Test"}""";
        mvc.perform(post(API + path).contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        flush();
        assertThat(count("select count(*) from " + path + " where user_id='ua' and request_borrow_id='ba'")).isOne();
        assertThat(count("select count(*) from history where id='hb' and return_date is null and error_date is null")).isOne();
        assertThat(count("select count(*) from history where user_id='ua'")).isEqualTo(3);
        assertThat(count("select count(*) from approval where user_id='ua' and status='PENDING'")).isEqualTo(2);
        String history = path.equals("return_device") ? "my-return-device" : "my-error-report";
        mvc.perform(get(API + "history/" + history)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].user.id", contains("ua")));
        mvc.perform(get(API + path + "/myInfo")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        if (path.equals("return_device")) {
            mvc.perform(get(API + "request_borrow/not-returned")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").isEmpty());
        }
        mvc.perform(post(API + path).contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        flush();
        assertThat(count("select count(*) from " + path)).isOne();
    }

    @ParameterizedTest
    @ValueSource(strings = {"return_device", "error_report"})
    void pendingLoanCannotBeUsed(String path) throws Exception {
        mvc.perform(post(API + path).contentType(APPLICATION_JSON).content("""
                {"requestBorrow_id":"pa"}"""))
                .andExpect(status().isBadRequest());
        flush();
        assertThat(count("select count(*) from history where id='hpa' and return_date is null and error_date is null")).isOne();
        assertThat(count("select count(*) from " + path)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"return_device", "error_report"})
    void inconsistentHistoryOwnerStopsWrite(String path) throws Exception {
        sql.update("update history set user_id='ub' where id='ha'");
        mvc.perform(post(API + path).contentType(APPLICATION_JSON).content("""
                {"requestBorrow_id":"ba"}"""))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value("NOT_FOUND"));
        flush();
        assertThat(count("select count(*) from history where id='ha' and return_date is null and error_date is null")).isOne();
        assertThat(count("select count(*) from " + path)).isZero();
    }

    @Test
    void absentAndForeignResourcesHaveSameError() throws Exception {
        for (String path : new String[]{"notification/nb", "notification/missing", "request_borrow/pb", "request_borrow/missing"}) {
            mvc.perform(delete(API + path)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(ErrorCode.RESOURCE_NOT_FOUND.getCode()))
                    .andExpect(jsonPath("$.message").value(ErrorCode.RESOURCE_NOT_FOUND.getMessage()))
                    .andExpect(jsonPath("$.data").doesNotExist());
        }
    }

    @Test
    void ownerCheckAlsoAppliesToDirectServiceCalls() {
        assertThatThrownBy(() -> borrows.deleteRequestBorrow("pb"))
                .isInstanceOf(AppException.class).hasMessage(ErrorCode.RESOURCE_NOT_FOUND.getMessage());
        assertThatThrownBy(() -> returns.createReturnDevice(new ReturnDeviceRequest("bb")))
                .isInstanceOf(AppException.class).hasMessage(ErrorCode.RESOURCE_NOT_FOUND.getMessage());
        flush();
        assertThat(count("select count(*) from request_borrow")).isEqualTo(4);
        assertThat(count("select count(*) from return_device")).isZero();
    }

    @Test
    void adminMethodsRequireRoleWithoutHttpFilter() {
        assertThatThrownBy(approvals::getAll).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> approvals.updateApproval(null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(histories::getAll).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(returns::getAllReturnDevice).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(returns::deleteAll).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> permissions.deletePermission("READ")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @WithMockUser(username = "manager", roles = "ADMIN")
    void adminCanSeeBothAccountsAndDecideOnlyOnce() throws Exception {
        mvc.perform(get(API + "history")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].user.id", containsInAnyOrder("ua", "ua", "ub", "ub")));
        mvc.perform(get(API + "approval/REQUEST_BORROW")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4));
        mvc.perform(put(API + "approval").contentType(APPLICATION_JSON).content("""
                {"id":"apb","status":"REJECTED"}"""))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("REJECTED"));
        flush();
        mvc.perform(put(API + "approval").contentType(APPLICATION_JSON).content("""
                {"id":"apb","status":"APPROVED"}"""))
                .andExpect(status().isConflict());
        flush();
        assertThat(count("select count(*) from approval where id='apb' and status='REJECTED'")).isOne();
        assertThat(count("select count(*) from notification where approval_id='apb' and user_id='ub'")).isOne();
        assertThat(count("select count(*) from notification")).isEqualTo(3);
    }

    @Test
    @WithMockUser(username = "manager", roles = {"ADMIN", "EMPLOYEE"})
    void multiRoleAccountStillSeesOnlyItsOwnPersonalData() throws Exception {
        for (String path : new String[]{"history/myInfo", "notification/myinfo", "request_borrow/myInfo",
                "return_device/myInfo", "error_report/myInfo"}) {
            mvc.perform(get(API + path)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        }
        mvc.perform(delete(API + "notification/na")).andExpect(status().isNotFound());
        flush();
        assertThat(count("select count(*) from notification where is_read=false")).isEqualTo(2);
    }

    @Test
    @WithMockUser(username = "manager", roles = "ADMIN")
    void invalidDecisionDoesNotGenerateNotifications() throws Exception {
        mvc.perform(put(API + "approval").contentType(APPLICATION_JSON).content("""
                {"id":"apb","status":"PENDING"}"""))
                .andExpect(status().isBadRequest());
        flush();
        assertThat(count("select count(*) from notification")).isEqualTo(2);
        assertThat(count("select count(*) from approval where id='apb' and approval_date is null")).isOne();
    }

    @Test
    void ownerCanSeeOnlyTheirOwnReturnAndErrorHistories() throws Exception {
        sql.update("insert into return_device(id,user_id,device_id,request_borrow_id) values ('ret-b','ub','d1','bb')");
        sql.update("insert into error_report(id,user_id,request_borrow_id) values ('err-b','ub','bb')");
        sql.update("""
                insert into history(id,user_id,return_device_id,error_report_id) values
                ('ret-hb','ub','ret-b',null), ('err-hb','ub',null,'err-b')
                """);
        for (String path : new String[]{"return_device/myInfo", "error_report/myInfo",
                "history/my-error-report", "history/my-return-device"}) {
            mvc.perform(get(API + path)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        }
    }
}
