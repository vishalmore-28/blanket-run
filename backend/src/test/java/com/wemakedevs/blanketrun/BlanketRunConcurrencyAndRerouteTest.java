package com.wemakedevs.blanketrun;

import com.wemakedevs.blanketrun.dto.AdminSummaryResponse;
import com.wemakedevs.blanketrun.dto.ClaimRequest;
import com.wemakedevs.blanketrun.dto.CreateBundleRequest;
import com.wemakedevs.blanketrun.dto.CreateShelterRequest;
import com.wemakedevs.blanketrun.dto.CreateVolunteerRequest;
import com.wemakedevs.blanketrun.dto.RaceSimulationResult;
import com.wemakedevs.blanketrun.dto.SplitClaimRequest;
import com.wemakedevs.blanketrun.dto.UpdateBundleRequest;
import com.wemakedevs.blanketrun.dto.UpdateShelterNeedsRequest;
import com.wemakedevs.blanketrun.exception.BadRequestException;
import com.wemakedevs.blanketrun.exception.ConcurrentClaimException;
import com.wemakedevs.blanketrun.model.BundleStatus;
import com.wemakedevs.blanketrun.model.ClaimStatus;
import com.wemakedevs.blanketrun.model.DonationBundle;
import com.wemakedevs.blanketrun.model.Shelter;
import com.wemakedevs.blanketrun.model.UrgencyLevel;
import com.wemakedevs.blanketrun.model.Volunteer;
import com.wemakedevs.blanketrun.model.VolunteerAvailability;
import com.wemakedevs.blanketrun.model.VolunteerClaim;
import com.wemakedevs.blanketrun.service.BlanketRunService;
import com.wemakedevs.blanketrun.store.InventoryStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:blanketrun_test;DB_CLOSE_DELAY=-1",
        "app.proof-dir=./target/test-proofs"
})
@AutoConfigureMockMvc
class BlanketRunConcurrencyAndRerouteTest {

    @Autowired
    private BlanketRunService service;

    @Autowired
    private InventoryStore store;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void fiveVolunteersConcurrentClaimAllowsExactlyOneWinnerAndNoDuplicateDeliveries() {
        DonationBundle bundle = service.createBundle(
                new CreateBundleRequest("cp-north", "5-Thread Concurrency Pack", 15, 5, 0)
        );
        RaceSimulationResult result = service.simulateRaceCondition(bundle.getId(), "sh-yamuna");

        assertThat(result.totalThreads()).isEqualTo(5);
        assertThat(result.successCount()).isEqualTo(1);
        assertThat(result.conflictCount()).isEqualTo(4);
        assertThat(result.passed()).isTrue();
        assertThat(result.finalBundleStatus()).isEqualTo("CLAIMED");

        long activeClaimsForBundle = store.findAllClaims().stream()
                .filter(c -> c.getBundleId().equals(bundle.getId()))
                .count();
        assertThat(activeClaimsForBundle).isEqualTo(1);
    }

    @Test
    void completeEndToEndWorkflowWithProofValidationAndAdminVerification() throws Exception {
        // 1. Create donation (10 blankets, 5 jackets)
        DonationBundle bundle = service.createBundle(
                new CreateBundleRequest("cp-north", "E2E Winter Pack", 10, 5, 0)
        );
        // 2. Create shelter needing 30 blankets, 5 fulfilled -> remaining 25
        Shelter shelter = service.createShelter(new CreateShelterRequest(
                "E2E Night Shelter", "North Zone", "+91-98000-11223",
                30, 10, UrgencyLevel.CRITICAL, "E2E test shelter", 28.68, 77.21
        ));
        assertThat(shelter.getRemainingBlanketsNeeded()).isEqualTo(30);

        // 3. Register volunteer
        Volunteer vol = service.registerVolunteer(new CreateVolunteerRequest("E2E Courier", "North Zone", "Van"));
        assertThat(vol.getAvailability()).isEqualTo(VolunteerAvailability.AVAILABLE);

        // 4. Claim bundle with volunteer 1
        VolunteerClaim claim = service.claimBundle(
                new ClaimRequest(bundle.getId(), shelter.getId(), vol.getName(), bundle.getVersion())
        );
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.CLAIMED);

        // 5. Duplicate claim with volunteer 2 rejected
        assertThatThrownBy(() -> service.claimBundle(
                new ClaimRequest(bundle.getId(), shelter.getId(), "Second Volunteer", 0L)
        )).isInstanceOf(ConcurrentClaimException.class);

        // 6. Cannot deliver before IN_TRANSIT or without proof
        MockMultipartFile validPng = new MockMultipartFile(
                "file", "proof.png", "image/png", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 1, 2, 3}
        );
        assertThatThrownBy(() -> service.completeDelivery(claim.getId(), validPng))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("IN_TRANSIT");

        service.startTransit(claim.getId());

        assertThatThrownBy(() -> service.completeDelivery(claim.getId(), null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("proof");

        // 7. Reject bad MIME type via HTTP
        MockMultipartFile badTxt = new MockMultipartFile("file", "note.txt", "text/plain", "bad".getBytes());
        mockMvc.perform(multipart("/api/claims/" + claim.getId() + "/deliver").file(badTxt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        // 8. Upload valid proof & complete delivery
        mockMvc.perform(multipart("/api/claims/" + claim.getId() + "/deliver").file(validPng))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.proofKey").isNotEmpty());

        // 9. Admin verifies delivery
        VolunteerClaim verified = service.verifyDelivery(claim.getId(), "Admin Reviewer");
        assertThat(verified.isVerifiedByAdmin()).isTrue();

        // 10. Verify shelter shortage updated (30 needed - 10 fulfilled = 20 remaining)
        Shelter updatedShelter = service.getShelter(shelter.getId());
        assertThat(updatedShelter.getBlanketsFulfilled()).isEqualTo(10);
        assertThat(updatedShelter.getRemainingBlanketsNeeded()).isEqualTo(20);

        // 11. Verify volunteer history & admin summary
        List<VolunteerClaim> history = service.getVolunteerDeliveries(vol.getId());
        assertThat(history).hasSize(1);
        AdminSummaryResponse summary = service.getAdminSummary();
        assertThat(summary.verifiedDeliveries()).isGreaterThanOrEqualTo(1);
        assertThat(summary.auditLog()).isNotEmpty();
    }

    @Test
    void bundleEditCancelAndFilterExcludeDeliveredAndCancelledFromAvailable() throws Exception {
        DonationBundle created = service.createBundle(
                new CreateBundleRequest("cp-central", "Editable Pack", 12, 4, 2)
        );
        DonationBundle updated = service.updateBundle(
                created.getId(),
                new UpdateBundleRequest("Edited Pack Name", 14, 6, 2, "cp-central")
        );
        assertThat(updated.getTitle()).isEqualTo("Edited Pack Name");
        assertThat(updated.getBlanketCount()).isEqualTo(14);

        mockMvc.perform(delete("/api/bundles/" + created.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        List<DonationBundle> available = service.listBundles(BundleStatus.AVAILABLE, null, null);
        assertThat(available).noneMatch(b -> b.getId().equals(created.getId()));
    }

    @Test
    void splitClaimAndMidRouteRerouteWorkEndToEnd() {
        DonationBundle bulk = service.createBundle(
                new CreateBundleRequest("cp-east", "Bulk Split Crate", 24, 10, 0)
        );
        VolunteerClaim split = service.splitClaim(
                new SplitClaimRequest(bulk.getId(), "sh-kashmere", "Riya", 12, 4, bulk.getVersion())
        );
        assertThat(split.getBlanketsCount()).isEqualTo(12);

        service.startTransit(split.getId());
        service.updateShelterNeeds("sh-kashmere", new UpdateShelterNeedsRequest(
                9, 4, UrgencyLevel.NORMAL, "Need reduced mid-route"
        ));

        VolunteerClaim flagged = service.getClaim(split.getId());
        assertThat(flagged.getStatus()).isEqualTo(ClaimStatus.REROUTE_SUGGESTED);
        assertThat(flagged.getSuggestedShelterId()).isNotBlank();

        VolunteerClaim rerouted = service.rerouteClaim(split.getId(), flagged.getSuggestedShelterId());
        assertThat(rerouted.getStatus()).isEqualTo(ClaimStatus.IN_TRANSIT);
    }

    @Test
    void restEndpointsForBundlesSheltersVolunteersAdminAndCsvExport() throws Exception {
        mockMvc.perform(get("/api/bundles").param("status", "AVAILABLE"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/shelters"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/volunteers"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDonations").isNumber());
        mockMvc.perform(get("/api/export/audit.csv"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/csv; charset=UTF-8"));
        mockMvc.perform(post("/api/volunteers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"API Test Vol\",\"zone\":\"East Zone\",\"vehicleType\":\"Bike\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.availability").value("AVAILABLE"));
    }
}
