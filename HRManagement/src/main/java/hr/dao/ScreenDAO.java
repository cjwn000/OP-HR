package hr.dao;
import hr.db.DBConnection;
import java.sql.*;
import java.util.*;
public class ScreenDAO {
    public static List<Object[]> query(String sql, Object... args) throws SQLException {
        try (Connection c=DBConnection.getConnection(); PreparedStatement p=c.prepareStatement(sql)) {
            for(int i=0;i<args.length;i++) p.setObject(i+1,args[i]);
            try(ResultSet r=p.executeQuery()) {
                List<Object[]> rows=new ArrayList<>(); int n=r.getMetaData().getColumnCount();
                while(r.next()){ Object[] row=new Object[n]; for(int i=0;i<n;i++) row[i]=r.getObject(i+1); rows.add(row); } return rows;
            }
        }
    }
    public static int update(String sql,Object... args) throws SQLException {
        try(Connection c=DBConnection.getConnection(); PreparedStatement p=c.prepareStatement(sql)){
            for(int i=0;i<args.length;i++) p.setObject(i+1,args[i]); return p.executeUpdate();
        }
    }
}
