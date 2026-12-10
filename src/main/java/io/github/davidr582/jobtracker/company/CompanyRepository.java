package io.github.davidr582.jobtracker.company;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    /*
     * "Derived Queries": Spring Data liest den Methodennamen und baut daraus SQL.
     *   existsByNameIgnoreCase  → SELECT ... WHERE lower(name) = lower(?)
     *   findAllByOrderByNameAsc → SELECT ... ORDER BY name ASC
     */

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    List<Company> findAllByOrderByNameAsc();

    /*
     * Eigene Abfrage in JPQL. Das sieht aus wie SQL, arbeitet aber mit Entities und
     * ihren Feldern ("a.company.id"), nicht mit Tabellen und Spalten.
     */
    @Query("select count(a) > 0 from JobApplication a where a.company.id = :companyId")
    boolean hasApplications(@Param("companyId") Long companyId);
}
