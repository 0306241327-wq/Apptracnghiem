package com.example.english12quiz.ui.profile

import android.annotation.SuppressLint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.toColorInt
import androidx.core.view.isGone
import android.widget.FrameLayout

@SuppressLint ("SetTextI18n")
class InformationActivity : AppCompatActivity () {

    companion object {
        const val EXTRA_TYPE = "information_type"

        const val TYPE_FAQ = "faq"
        const val TYPE_TERMS = "terms"
        const val TYPE_PRIVACY = "privacy"

        private const val BLUE = "#2455E8"
        private const val DARK = "#17233F"
        private const val GRAY = "#718096"
        private const val BACKGROUND = "#F5F7FC"
    }

    private lateinit var content: LinearLayout

    override fun onCreate (savedInstanceState: Bundle?) {
        super.onCreate (savedInstanceState)

        val type = intent.getStringExtra (EXTRA_TYPE) ?: TYPE_FAQ

        // Layout gốc
        val root = LinearLayout (this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor (BACKGROUND.toColorInt ())
        }

        // Phần tiêu đề
        val header = LinearLayout (this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding (dp (20), dp (22), dp (20), dp (22))
            setBackgroundColor (BLUE.toColorInt ())
        }

        val back = TextView (this).apply {
            text = "‹  Quay lại"
            textSize = 16f
            setTextColor (android.graphics.Color.WHITE)
            setPadding (0, 0, 0, dp (15))
            setOnClickListener {
                finish ()
            }
        }

        val title = TextView (this).apply {
            text = when (type) {
                TYPE_FAQ -> "Câu hỏi thường gặp"
                TYPE_TERMS -> "Điều khoản sử dụng"
                TYPE_PRIVACY -> "Chính sách quyền riêng tư"
                else -> "Thông tin"
            }
            textSize = 24f
            setTypeface (null, Typeface.BOLD)
            setTextColor (android.graphics.Color.WHITE)
        }

        val subtitle = TextView (this).apply {
            text = "ENGLISH12 QUIZ"
            textSize = 12f
            setTextColor (android.graphics.Color.WHITE)
            setPadding (0, dp (7), 0, 0)
        }

        header.addView (back)
        header.addView (title)
        header.addView (subtitle)

        // Khu vực nội dung
        content = LinearLayout (this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding (dp (18), dp(18), dp (18), dp (24))
        }

        // Hiển thị nội dung theo loại thông tin
        when (type) {
            TYPE_FAQ -> showFaq ()
            TYPE_TERMS -> showTerms ()
            TYPE_PRIVACY -> showPrivacy ()
            else -> showFaq ()
        }

        // ScrollView chỉ chứa content, không chứa root
        val scrollView = ScrollView (this).apply {
            isFillViewport = true
            addView (
                content,
                FrameLayout.LayoutParams (
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        root.addView (header)

        root.addView (
            scrollView,
            LinearLayout.LayoutParams (
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView (root)
    }

    // FAQ
    private fun showFaq () {
        addIntro (
            "Xin chào!",
            "Dưới đây là những câu hỏi thường gặp khi sử dụng English12 Quiz. " +
                    "Nhấn vào từng câu hỏi để xem hướng dẫn."
        )

        val questions = listOf (
            "1. Làm thế nào để đăng ký tài khoản?" to
                    "Mở ứng dụng, chọn đăng ký tài khoản, nhập email và mật khẩu " +
                    "theo hướng dẫn. Sau khi đăng ký thành công, bạn có thể đăng nhập.",

            "2. Tôi quên mật khẩu thì phải làm sao?" to
                    "Tại màn hình đăng nhập, chọn chức năng quên mật khẩu. " +
                    "Nhập email đã đăng ký để nhận liên kết đặt lại mật khẩu.",

            "3. Làm thế nào để đổi tên hiển thị?" to
                    "Mở Hồ sơ cá nhân, chọn Chỉnh sửa tên hiển thị, nhập tên mới " +
                    "và nhấn Lưu.",

            "4. Làm thế nào để tìm đề thi?" to
                    "Mở mục Quizzes hoặc Khám phá đề thi. Danh sách sẽ hiển thị " +
                    "những đề thi được mở cho tài khoản của bạn.",

            "5. Làm thế nào để bắt đầu làm bài?" to
                    "Chọn một đề thi, xem thông tin trước khi thi và nhấn bắt đầu " +
                    "nếu đề đang cho phép tham gia.",

            "6. Tôi có thể xem lại kết quả ở đâu?" to
                    "Mở mục Results hoặc chọn Kết quả của tôi trong hồ sơ để xem " +
                    "điểm và lịch sử làm bài đã được lưu.",

            "7. Điểm bài thi được tính như thế nào?" to
                    "Điểm được tính dựa trên số câu trả lời đúng và tổng số câu hỏi, " +
                    "theo cách chấm điểm được cấu hình cho bài thi.",

            "8. Nếu mất Internet khi làm bài thì sao?" to
                    "Hãy kiểm tra lại kết nối mạng. Việc lưu và nộp bài phụ thuộc " +
                    "vào cơ chế xử lý của bài thi; bạn không nên thoát ứng dụng " +
                    "khi chưa xác nhận bài đã được nộp.",

            "9. Giáo viên tạo đề thi như thế nào?" to
                    "Giáo viên đăng nhập bằng tài khoản có quyền giáo viên, mở " +
                    "khu vực quản lý và chọn chức năng tạo đề thi.",

            "10. Giáo viên thêm câu hỏi vào đề ở đâu?" to
                    "Mở đề thi cần chỉnh sửa và sử dụng chức năng quản lý câu hỏi " +
                    "để thêm nội dung, đáp án và thông tin liên quan.",

            "11. Tôi có thể bật thông báo không?" to
                    "Mở Hồ sơ cá nhân, chọn Cài đặt thông báo và bật hoặc tắt " +
                    "những loại thông báo mong muốn.",

            "12. Làm thế nào để đăng xuất?" to
                    "Mở Hồ sơ cá nhân và chọn Đăng xuất tài khoản."
        )

        questions.forEach { (question, answer) ->
            addExpandable (question, answer)
        }
    }

    // TERMS OF USE
    private fun showTerms () {
        addIntro (
            "Điều khoản sử dụng English12 Quiz",
            "Vui lòng đọc các điều khoản dưới đây trước khi tiếp tục sử dụng ứng dụng."
        )

        addSection (
            "1. Chấp nhận điều khoản",
            "Khi đăng ký hoặc sử dụng English12 Quiz, người dùng xác nhận " +
                    "đã đọc và đồng ý tuân thủ các điều khoản được trình bày trong " +
                    "chính sách này."
        )

        addSection (
            "2. Tài khoản người dùng",
            "Người dùng cần cung cấp thông tin đăng ký chính xác, bảo mật " +
                    "thông tin đăng nhập và chịu trách nhiệm đối với hoạt động " +
                    "được thực hiện thông qua tài khoản của mình."
        )

        addSection (
            "3. Quy định dành cho học sinh",
            "Học sinh sử dụng ứng dụng cho mục đích học tập và luyện tập. " +
                    "Không được cố ý gian lận, can thiệp dữ liệu hoặc sử dụng " +
                    "công cụ trái phép để thay đổi kết quả bài thi."
        )

        addSection (
            "4. Quy định dành cho giáo viên",
            "Giáo viên chịu trách nhiệm về nội dung đề thi, câu hỏi, đáp án " +
                    "và thông tin học tập do mình tạo hoặc quản lý."
        )

        addSection (
            "5. Quy định khi làm bài kiểm tra",
            "Người dùng cần tuân thủ thời gian, hướng dẫn và quy định của " +
                    "từng bài thi. Việc nộp bài có thể được thực hiện tự động " +
                    "khi hết thời gian nếu bài thi hỗ trợ chức năng này."
        )

        addSection (
            "6. Kết quả và dữ liệu học tập",
            "Kết quả hiển thị phụ thuộc vào dữ liệu được hệ thống ghi nhận. " +
                    "Người dùng không được tự ý sửa đổi hoặc giả mạo kết quả."
        )

        addSection (
            "7. Hành vi bị nghiêm cấm",
            "Nghiêm cấm truy cập trái phép, phá hoại hệ thống, phát tán mã độc, " +
                    "thu thập dữ liệu của người khác hoặc lợi dụng ứng dụng " +
                    "cho mục đích gây hại."
        )

        addSection (
            "8. Quyền và trách nhiệm của người dùng",
            "Người dùng có trách nhiệm bảo vệ tài khoản, cung cấp thông tin " +
                    "phù hợp và thông báo khi phát hiện vấn đề bảo mật."
        )

        addSection (
            "9. Thay đổi dịch vụ",
            "English12 Quiz có thể cập nhật, điều chỉnh hoặc tạm ngừng một số " +
                    "tính năng để bảo trì và cải thiện chất lượng ứng dụng."
        )

        addSection (
            "10. Cập nhật điều khoản",
            "Điều khoản có thể được cập nhật khi ứng dụng thay đổi. Người dùng " +
                    "nên kiểm tra nội dung này định kỳ."
        )
    }

    // PRIVACY POLICY
    private fun showPrivacy () {
        addIntro (
            "Chính sách quyền riêng tư",
            "English12 Quiz tôn trọng quyền riêng tư và hướng đến việc bảo vệ " +
                    "thông tin cá nhân của người dùng."
        )

        addSection (
            "1. Thông tin có thể được thu thập",
            "Ứng dụng có thể xử lý thông tin tài khoản như tên hiển thị, " +
                    "địa chỉ email, vai trò người dùng, lịch sử làm bài và kết quả học tập."
        )

        addSection (
            "2. Mục đích sử dụng thông tin",
            "Thông tin được sử dụng để xác thực tài khoản, cung cấp chức năng " +
                    "học tập, quản lý đề thi, lưu kết quả và cải thiện trải nghiệm."
        )

        addSection (
            "3. Lưu trữ dữ liệu",
            "Dữ liệu có thể được lưu trữ bằng các dịch vụ Firebase được cấu hình " +
                    "cho ứng dụng. Việc lưu trữ thực tế phụ thuộc vào cấu hình " +
                    "và triển khai của hệ thống."
        )

        addSection (
            "4. Bảo vệ tài khoản",
            "Người dùng cần giữ bí mật mật khẩu, không chia sẻ mã xác thực " +
                    "và đăng xuất khi sử dụng thiết bị công cộng."
        )

        addSection (
            "5. Quyền truy cập và chỉnh sửa",
            "Người dùng có thể yêu cầu cập nhật thông tin cá nhân thông qua " +
                    "các chức năng được cung cấp trong ứng dụng."
        )

        addSection (
            "6. Xóa tài khoản",
            "Người dùng có thể yêu cầu xóa tài khoản. Phạm vi dữ liệu bị xóa " +
                    "cần được xác định theo quy trình xóa dữ liệu của hệ thống."
        )

        addSection (
            "7. Chia sẻ dữ liệu",
            "Thông tin chỉ nên được chia sẻ khi cần thiết để vận hành ứng dụng, " +
                    "đáp ứng yêu cầu hợp pháp hoặc khi người dùng đã đồng ý."
        )

        addSection (
            "8. Dịch vụ bên thứ ba",
            "Ứng dụng có thể sử dụng dịch vụ của bên thứ ba như Firebase " +
                    "để xác thực, lưu trữ và vận hành các tính năng."
        )

        addSection (
            "9. An toàn thông tin",
            "Chúng tôi hướng đến việc sử dụng các biện pháp kỹ thuật và quản lý " +
                    "phù hợp để hạn chế truy cập trái phép, mất mát hoặc thay đổi dữ liệu."
        )

        addSection (
            "10. Cập nhật chính sách",
            "Chính sách này có thể được điều chỉnh khi ứng dụng thay đổi. " +
                    "Người dùng nên xem lại nội dung khi có bản cập nhật."
        )

        addSection (
            "Lưu ý",
            "Đây là nội dung dự thảo minh họa. Chủ sở hữu ứng dụng cần rà soát " +
                    "và điều chỉnh để phản ánh chính xác dữ liệu thực tế được thu thập, " +
                    "thời gian lưu trữ, quyền truy cập và các dịch vụ đang sử dụng."
        )
    }

    // UI HELPERS
    private fun addIntro (title: String, description: String) {
        addCard {
            addText (title, 18f, DARK, true)
            addText (description, 14f, GRAY, false, dp (9))
        }
    }

    private fun addSection (title: String, body: String) {
        addCard {
            addText (title, 16f, BLUE, true)
            addText (body, 14f, DARK, false, dp (8))
        }
    }

    private fun addExpandable (title: String, answer: String) {
        val card = createCard ()

        val question = TextView (this).apply {
            text = "＋  $title"
            textSize = 15f
            setTextColor (DARK.toColorInt ())
            setTypeface (null, Typeface.BOLD)
            setPadding (dp(15), dp (16), dp (15), dp (16))
        }

        val answerView = TextView (this).apply {
            text = answer
            textSize = 14f
            setTextColor (GRAY.toColorInt ())
            setPadding (dp (15), 0, dp (15), dp (16))
            visibility = View.GONE
        }

        question.setOnClickListener {
            val expanded = answerView.isGone

            answerView.visibility = if (expanded) {
                View.VISIBLE
            } else {
                View.GONE
            }

            question.text = if (expanded) {
                "−  $title"
            } else {
                "＋  $title"
            }
        }

        card.addView (question)
        card.addView (answerView)
        content.addView (card)
    }

    private fun addCard (block: LinearLayout.() -> Unit) {
        val card = createCard ()
        card.block ()
        content.addView (card)
    }

    private fun createCard (): LinearLayout {
        return LinearLayout (this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding (dp (15), dp(15), dp (15), dp (15))

            background = GradientDrawable ().apply {
                setColor (android.graphics.Color.WHITE)
                cornerRadius = dp (14).toFloat ()
            }

            elevation = dp (2).toFloat ()

            layoutParams = LinearLayout.LayoutParams (
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp (12)
            }
        }
    }

    private fun addText (
        value: String,
        size: Float,
        color: String,
        bold: Boolean,
        top: Int = 0
    ) {
        content.addView (
            TextView (this).apply {
                text = value
                textSize = size
                setTextColor(color.toColorInt ())

                if (bold) {
                    setTypeface (null, Typeface.BOLD)
                }

                setPadding (0, top, 0, 0)
            }
        )
    }

    private fun dp (value: Int): Int {
        return (value * resources.displayMetrics.density).toInt ()
    }
}
