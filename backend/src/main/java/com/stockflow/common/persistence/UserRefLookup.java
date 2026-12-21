package com.stockflow.common.persistence;

import com.stockflow.user.repository.AppUserRepository;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Đổi danh sách id người tạo, người sửa thành UserRef trong một truy vấn (dùng chung cho kho và danh mục). */
@Component
public class UserRefLookup {

    private final AppUserRepository users;

    public UserRefLookup(AppUserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public Map<Long, UserRef> byIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return users.findRefsByIdIn(ids).stream().collect(Collectors.toMap(UserRef::id, Function.identity()));
    }

    /** Người có thể không còn trong map nếu id lạ; trả ref chỉ có id để client vẫn hiện được. */
    public static UserRef pick(Map<Long, UserRef> refs, Long id) {
        if (id == null) {
            return null;
        }
        UserRef ref = refs.get(id);
        return ref != null ? ref : new UserRef(id, null);
    }
}
