package io.github.davidr582.jobtracker.company;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Alle Abfragen, die der Service nutzt, enthalten die ownerId. Damit kann man
 * fremde Firmen gar nicht erst laden: Es gibt keine Methode, die es erlauben würde.
 * (findById aus JpaRepository existiert zwar noch, wird aber nirgends verwendet.)
 */
public interface CompanyRepository extends JpaRepository<Company, Long> {

    /*
     * "Derived Queries": Spring Data liest den Methodennamen und baut daraus SQL.
     *   findByIdAndOwnerId                  → ... WHERE id = ? AND owner_id = ?
     *   existsByOwnerIdAndNameIgnoreCase    → ... WHERE owner_id = ? AND lower(name) = lower(?)
     *   findAllByOwnerIdOrderByNameAsc      → ... WHERE owner_id = ? ORDER BY name ASC
     */

    Optional<Company> findByIdAndOwnerId(Long id, Long ownerId);

    boolean existsByOwnerIdAndNameIgnoreCase(Long ownerId, String name);

    Optional<Company> findByOwnerIdAndNameIgnoreCase(Long ownerId, String name);

    boolean existsByOwnerIdAndNameIgnoreCaseAndIdNot(Long ownerId, String name, Long id);

    List<Company> findAllByOwnerIdOrderByNameAsc(Long ownerId);

    /*
     * Eigene Abfrage in JPQL. Das sieht aus wie SQL, arbeitet aber mit Entities und
     * ihren Feldern ("a.company.id"), nicht mit Tabellen und Spalten.
     */
    @Query("select count(a) > 0 from JobApplication a where a.company.id = :companyId")
    boolean hasApplications(@Param("companyId") Long companyId);
}
