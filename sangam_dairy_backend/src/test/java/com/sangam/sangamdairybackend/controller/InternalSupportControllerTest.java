package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.SupportServiceSecurityConfig;
import com.sangam.sangamdairybackend.dto.SupportAssignmentRequest;
import com.sangam.sangamdairybackend.dto.SupportReplyRequest;
import com.sangam.sangamdairybackend.dto.SupportStatusRequest;
import com.sangam.sangamdairybackend.service.SupportManagementService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InternalSupportController.class)
@Import(SupportServiceSecurityConfig.class)
@TestPropertySource(properties = {
    "support.service-jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
    "support.service-jwt.issuer=test-support-issuer",
    "support.service-jwt.audience=test-support-audience",
    "support.service-jwt.subject=test-support-service",
    "support.service-jwt.scope=support:manage",
    "support.service-jwt.max-lifetime-seconds=300"
})
class InternalSupportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SupportManagementService supportManagementService;

    @Test
    void rejectsRequestWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/tickets"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void getsTicketsWithAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/tickets")
                .param("page", "0")
                .param("size", "20")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService).getTickets(
            isNull(), isNull(), isNull(), isNull(),
            isNull(), isNull(), eq(0), eq(20)
        );
    }

    @Test
    void getsTicketDetailsWithAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/tickets/101")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService).getTicket(101L);
    }

    @Test
    void getsTicketMessagesWithAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/tickets/101/messages")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService).getMessages(101L);
    }

    @Test
    void submitsAdminReplyWithValidRequest() throws Exception {
        mockMvc.perform(post("/api/internal/support/tickets/101/messages")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "adminId": 10,
                      "message": "We are checking your issue."
                    }
                    """))
            .andExpect(status().isCreated());

        verify(supportManagementService)
            .reply(eq(101L), any(SupportReplyRequest.class));
    }

    @Test
    void rejectsAdminReplyWithInvalidRequest() throws Exception {
        mockMvc.perform(post("/api/internal/support/tickets/101/messages")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "adminId": 0,
                      "message": " "
                    }
                    """))
            .andExpect(status().isBadRequest());

        verify(supportManagementService, never())
            .reply(anyLong(), any(SupportReplyRequest.class));
    }

    @Test
    void updatesTicketStatusWithValidRequest() throws Exception {
        mockMvc.perform(patch("/api/internal/support/tickets/101/status")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "status": "IN_PROGRESS",
                      "updatedByAdminId": 10
                    }
                    """))
            .andExpect(status().isOk());

        verify(supportManagementService)
            .updateStatus(eq(101L), any(SupportStatusRequest.class));
    }

    @Test
    void rejectsStatusUpdateWithInvalidRequest() throws Exception {
        mockMvc.perform(patch("/api/internal/support/tickets/101/status")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "status": " ",
                      "updatedByAdminId": 0
                    }
                    """))
            .andExpect(status().isBadRequest());

        verify(supportManagementService, never())
            .updateStatus(anyLong(), any(SupportStatusRequest.class));
    }

    @Test
    void assignsTicketWithValidRequest() throws Exception {
        mockMvc.perform(patch("/api/internal/support/tickets/101/assign")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "assignedAdminId": 20,
                      "assignedByAdminId": 10
                    }
                    """))
            .andExpect(status().isOk());

        verify(supportManagementService)
            .assignTicket(eq(101L), any(SupportAssignmentRequest.class));
    }

    @Test
    void rejectsAssignmentWithInvalidRequest() throws Exception {
        mockMvc.perform(patch("/api/internal/support/tickets/101/assign")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "assignedAdminId": 0,
                      "assignedByAdminId": 10
                    }
                    """))
            .andExpect(status().isBadRequest());

        verify(supportManagementService, never())
            .assignTicket(anyLong(), any(SupportAssignmentRequest.class));
    }

    @Test
    void getsSupportSummaryWithAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/summary")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService).getSummary();
    }

    @Test
    void getsCustomerTicketHistoryWithAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/customers/CUST-101/tickets")
                .param("page", "0")
                .param("size", "20")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService)
            .getCustomerTickets("CUST-101", 0, 20);
    }
}