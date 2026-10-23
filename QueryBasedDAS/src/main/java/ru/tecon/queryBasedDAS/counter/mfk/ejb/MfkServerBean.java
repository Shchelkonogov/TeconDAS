package ru.tecon.queryBasedDAS.counter.mfk.ejb;

import org.apache.http.client.utils.URIBuilder;
import org.slf4j.Logger;
import ru.tecon.uploaderService.model.Config;

import javax.annotation.Resource;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.inject.Inject;
import javax.sql.DataSource;
import java.net.URI;
import java.net.URISyntaxException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

/**
 * @author Maksim Shchelkonogov
 * 27.08.2026
 */
@Stateless
public class MfkServerBean {

    private static final String SELECT_SERVER = "select id, scheme, host, port, path from mfk_server where name = ?";
    private static final String SELECT_CONFIG = "select name from mfk_config where server_id = ?";

    @Inject
    private Logger logger;

    @Resource(name = "jdbc/mfk")
    private DataSource ds;

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public Map<String, URI> getURI(Set<String> objectNameList,
                                   List<String> paths,
                                   Map<String, String> parameters) {
        Map<String, URI> result = new HashMap<>();

        try (Connection connect = ds.getConnection();
             PreparedStatement stm = connect.prepareStatement(SELECT_SERVER)) {
            for (String objectName: objectNameList) {
                stm.setString(1, objectName);
                ResultSet res = stm.executeQuery();
                if (res.next()) {
                    ArrayList<String> path = new ArrayList<>(Arrays.asList(res.getString("path").split("/")));
                    path.removeIf(String::isEmpty);
                    path.addAll(paths);

                    URIBuilder uriBuilder = new URIBuilder()
                            .setScheme(res.getString("scheme"))
                            .setHost(res.getString("host"))
                            .setPort(res.getInt("port"))
                            .setPathSegments(path);

                    parameters.forEach(uriBuilder::addParameter);

                    result.put(objectName, uriBuilder.build());
                }
            }
        } catch (SQLException | URISyntaxException e) {
            logger.warn("Error load URI {}", objectNameList, e);
        }

        return result;
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public Set<Config> getServerConfig(String object) {
        Set<Config> result = new HashSet<>();
        try (Connection connect = ds.getConnection();
             PreparedStatement stmServer = connect.prepareStatement(SELECT_SERVER);
             PreparedStatement stm = connect.prepareStatement(SELECT_CONFIG)) {
            stmServer.setString(1, object.split("_")[0]);
            ResultSet resServer = stmServer.executeQuery();
            if (resServer.next()) {
                // Загрузка исторической конфигурации
                stm.setInt(1, resServer.getInt("id"));
                ResultSet res = stm.executeQuery();
                while (res.next()) {
                    String value = res.getString(1);
                    if (value.contains("::")) {
                        String[] split = value.split("::");
                        result.add(new Config(split[0], split[1]));
                    } else {
                        result.add(new Config(value));
                    }
                }
            }
        } catch (SQLException e) {
            logger.warn("Error load config for {}", object, e);
        }

        return result;
    }
}
