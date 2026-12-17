package com.optimize.elykia.integration;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.AccountStatus;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.AccountRepository;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.finance.domain.CommercialCreditBalance;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCreditBalanceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Exécute sur PostgreSQL les agrégats JPQL de la synthèse de clôture d'exercice (Lot 6.3). */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class YearEndReadinessQueriesPostgresIntegrationTest extends IntegrationTestSupport {

    private static final long AGENCY = 990_001L;
    private static final long OTHER_AGENCY = 990_002L;

    @Autowired private AccountRepository accountRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private CommercialCreditBalanceRepository creditBalanceRepository;

    @Test
    void activeAccountsBalanceIsScopedByAgencyAndAcceptsNull() {
        double globalBefore = sumAccounts(null);
        persistAccount("ye-a", AGENCY, 1000, AccountStatus.ACTIF);
        persistAccount("ye-b", AGENCY, 500, AccountStatus.CREATED);
        persistAccount("ye-c", OTHER_AGENCY, 300, AccountStatus.ACTIF);

        assertThat(sumAccounts(AGENCY)).isEqualTo(1000);
        assertThat(sumAccounts(OTHER_AGENCY)).isEqualTo(300);
        assertThat(sumAccounts(null) - globalBefore).isEqualTo(1300);
    }

    @Test
    void commercialCreditBalanceIsScopedByAgencyAndAcceptsNull() {
        BigDecimal globalBefore = creditBalanceRepository.sumBalanceByAgency(null);
        persistCredit("ye.one", AGENCY, "250.00");
        persistCredit("ye.two", OTHER_AGENCY, "100.00");

        assertThat(creditBalanceRepository.sumBalanceByAgency(AGENCY)).isEqualByComparingTo("250");
        assertThat(creditBalanceRepository.sumBalanceByAgency(null).subtract(globalBefore))
                .isEqualByComparingTo("350");
        assertThat(creditBalanceRepository.sumBalanceByAgency(990_003L)).isEqualByComparingTo("0");
    }

    private double sumAccounts(Long agencyId) {
        return accountRepository.sumActiveAccountsBalanceByAgency(State.DELETED, AccountStatus.ACTIF, agencyId);
    }

    private void persistAccount(String code, long agencyId, double balance, AccountStatus status) {
        Client client = new Client();
        client.setFirstname(code);
        client.setLastname("YearEnd");
        client.setCode(code);
        client.setPhone(code);
        client.setCollector("it.year.end");
        client.setClientType(ClientType.CLIENT);
        client.setAgencyId(agencyId);
        client = clientRepository.saveAndFlush(client);

        Account account = new Account();
        account.setAccountNumber(code);
        account.setClient(client);
        account.setAccountBalance(balance);
        account.setStatus(status);
        accountRepository.saveAndFlush(account);
    }

    private void persistCredit(String username, long agencyId, String amount) {
        CommercialCreditBalance balance = new CommercialCreditBalance();
        balance.setAgencyId(agencyId);
        balance.setCommercialUsername(username);
        balance.setBalance(new BigDecimal(amount));
        creditBalanceRepository.saveAndFlush(balance);
    }
}
