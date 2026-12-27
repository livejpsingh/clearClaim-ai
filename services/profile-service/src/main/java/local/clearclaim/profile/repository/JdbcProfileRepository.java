package local.clearclaim.profile.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import local.clearclaim.profile.domain.UserProfile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProfileRepository implements ProfileRepository {
    private final JdbcTemplate jdbc;
    private final RowMapper<UserProfile> mapper = this::map;

    public JdbcProfileRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public Optional<UserProfile> findBySubject(String subject) {
        return jdbc.query("select subject, username, display_name, email, job_title, phone, updated_at from profile_service.user_profile where subject = ?", mapper, subject).stream().findFirst();
    }

    @Override
    public UserProfile save(UserProfile profile) {
        jdbc.update("""
            insert into profile_service.user_profile(subject, username, display_name, email, job_title, phone, updated_at)
            values (?, ?, ?, ?, ?, ?, now())
            on conflict (subject) do update set username=excluded.username, display_name=excluded.display_name,
                email=excluded.email, job_title=excluded.job_title, phone=excluded.phone, updated_at=now()
            """, profile.subject(), profile.username(), profile.displayName(), profile.email(), profile.jobTitle(), profile.phone());
        return findBySubject(profile.subject()).orElseThrow();
    }

    private UserProfile map(ResultSet rs, int row) throws SQLException {
        return new UserProfile(rs.getString("subject"), rs.getString("username"), rs.getString("display_name"), rs.getString("email"),
            rs.getString("job_title"), rs.getString("phone"), rs.getObject("updated_at", java.time.OffsetDateTime.class));
    }
}
